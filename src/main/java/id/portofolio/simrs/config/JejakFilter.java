package id.portofolio.simrs.config;

import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Memberi setiap permintaan satu ID lacak, mengembalikannya di header
 * {@code X-Request-Id}, dan mencatat satu baris log ringkas per permintaan.
 * <p>Bila klien/proxy sudah mengirim {@code X-Request-Id}, nilai itu dipakai
 * ulang sehingga jejak di log server bisa disambungkan dengan jejak di
 * load balancer. Nilai dari klien dibersihkan dan dibatasi panjangnya agar
 * tidak bisa menyuntikkan baris log palsu atau membanjiri penyimpanan log.</p>
 */
@Priority(Priorities.AUTHENTICATION - 10) // sebelum AuthFilter agar penolakan 401 pun punya ID
public class JejakFilter implements ContainerRequestFilter, ContainerResponseFilter {

    public static final String HEADER = "X-Request-Id";
    private static final String PROPERTY = "idLacak";
    private static final Pattern AMAN = Pattern.compile("[A-Za-z0-9._:-]{1,64}");

    @Override
    public void filter(ContainerRequestContext ctx) {
        ctx.setProperty(PROPERTY, bersihkan(ctx.getHeaderString(HEADER)));
        long mulai = System.nanoTime();
        ctx.setProperty("mulaiNano", mulai);
    }

    @Override
    public void filter(ContainerRequestContext req, ContainerResponseContext res) {
        String id = (String) req.getProperty(PROPERTY);
        res.getHeaders().putSingle(HEADER, id);

        Object mulai = req.getProperty("mulaiNano");
        String aktor = "anonim";
        IdentitasPetugas siapa = AuthFilter.identitas(req);
        if (siapa != null) aktor = siapa.username();

        // Satu baris per permintaan: cukup untuk melacak tanpa membocorkan isi body/PII.
        System.out.printf("INFO akses id=%s metode=%s jalur=%s status=%d aktor=%s durasi_ms=%d%n",
                id, req.getMethod(), req.getUriInfo().getPath(), res.getStatus(),
                aktor, mulai == null ? -1 : (System.nanoTime() - (long) mulai) / 1_000_000);
    }

    /** Pakai ID klien hanya bila bentuknya wajar; selain itu buat yang baru. */
    private static String bersihkan(String dariKlien) {
        if (dariKlien != null && AMAN.matcher(dariKlien).matches()) return dariKlien;
        return UUID.randomUUID().toString();
    }
}
