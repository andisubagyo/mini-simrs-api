package id.portofolio.simrs.config;

import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.entity.IdempotencyRecord;
import id.portofolio.simrs.service.Database;
import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Menjalankan blok kode secara idempoten untuk request POST yang membawa
 * header {@code Idempotency-Key}.
 * <p>Bila key sudah pernah dipakai aktor yang sama:
 * <ul>
 *   <li>body identik  → kembalikan respons tersimpan (retry wajar);</li>
 *   <li>body berbeda  → 422, karena key tidak boleh dipakai ulang untuk aksi lain.</li>
 * </ul>
 * Bila belum pernah dipakai, blok dijalankan lalu hasilnya disimpan.</p>
 */
public class Idempotensi {

    public static final String HEADER = "Idempotency-Key";

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper()
                    .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
                    .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final Database db;

    @Inject
    public Idempotensi(Database db) {
        this.db = db;
    }

    public record Hasil(int status, String body) { }

    /** Serialisasi stabil untuk sidik jari body & penyimpanan respons. */
    public static String json(Object nilai) {
        try {
            return JSON.writeValueAsString(nilai);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Gagal serialisasi JSON", e);
        }
    }

    /** Jalankan {@code kerja} bila key belum ada; kembalikan hasil lama bila sudah. */
    public Hasil jalankan(ContainerRequestContext ctx, String bodyPermintaan, java.util.function.Supplier<Hasil> kerja) {
        String kunci = ctx.getHeaderString(HEADER);
        if (kunci == null || kunci.isBlank()) return kerja.get();
        if (kunci.length() > 100) {
            throw id.portofolio.simrs.service.ApiException.badRequest("Idempotency-Key maksimal 100 karakter");
        }

        IdentitasPetugas id = AuthFilter.identitas(ctx);
        String aktor = id == null ? "sistem" : id.username();
        String sidik = sha256(bodyPermintaan == null ? "" : bodyPermintaan);

        Optional<IdempotencyRecord> lama = cari(kunci, aktor);
        if (lama.isPresent()) {
            IdempotencyRecord r = lama.get();
            if (!r.getSidikBody().equals(sidik)) {
                throw new id.portofolio.simrs.service.ApiException(422,
                        "Idempotency-Key sudah dipakai untuk request dengan isi berbeda");
            }
            return new Hasil(r.getStatusHttp(), r.getRespons());
        }

        Hasil hasil = kerja.get();
        simpan(kunci, aktor, sidik, hasil);
        return hasil;
    }

    private Optional<IdempotencyRecord> cari(String kunci, String aktor) {
        return db.tx(em -> em.createQuery(
                        "select r from IdempotencyRecord r where r.kunci = :k and r.aktor = :a",
                        IdempotencyRecord.class)
                .setParameter("k", kunci).setParameter("a", aktor)
                .getResultStream().findFirst());
    }

    private void simpan(String kunci, String aktor, String sidik, Hasil hasil) {
        try {
            db.tx(em -> {
                em.persist(new IdempotencyRecord(kunci, aktor, sidik, hasil.status(), hasil.body()));
                return null;
            });
        } catch (RuntimeException e) {
            // Balapan: request bersamaan dengan key yang sama. Yang kalah cukup
            // membaca hasil pemenang agar keduanya melihat respons identik.
            cari(kunci, aktor).orElseThrow(() -> e);
        }
    }

    static String sha256(String teks) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(teks.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 tidak tersedia", e);
        }
    }

    /** Respons JSON dari hasil tersimpan. */
    public static Response keResponse(Hasil h) {
        return Response.status(h.status()).type(MediaType.APPLICATION_JSON).entity(h.body()).build();
    }

    public static ApiResponse<Object> error422(String pesan) {
        return ApiResponse.error(422, pesan);
    }
}
