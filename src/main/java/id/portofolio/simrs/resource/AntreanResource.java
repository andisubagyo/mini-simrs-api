package id.portofolio.simrs.resource;

import id.portofolio.simrs.config.AuthFilter;
import id.portofolio.simrs.config.BolehDiaksesOleh;
import id.portofolio.simrs.config.Idempotensi;
import id.portofolio.simrs.config.IdentitasPetugas;
import id.portofolio.simrs.dto.AntreanRequest;
import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.dto.BayarTagihanRequest;
import id.portofolio.simrs.dto.ResepRequest;
import id.portofolio.simrs.dto.RingkasanPoli;
import id.portofolio.simrs.dto.TagihanItemRequest;
import id.portofolio.simrs.dto.UbahStatusRequest;
import id.portofolio.simrs.dto.TutupKunjunganRequest;
import id.portofolio.simrs.entity.Antrean;
import id.portofolio.simrs.entity.Antrean.Status;
import id.portofolio.simrs.entity.AuditLog.Aksi;
import id.portofolio.simrs.entity.Kunjungan;
import id.portofolio.simrs.entity.Pasien;
import id.portofolio.simrs.entity.Resep;
import id.portofolio.simrs.entity.Tagihan;
import id.portofolio.simrs.service.AntreanService;
import id.portofolio.simrs.service.ApiException;
import id.portofolio.simrs.service.AuditService;
import id.portofolio.simrs.service.KunjunganService;
import id.portofolio.simrs.service.TagihanService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

@Path("/antrean")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AntreanResource {

    @Inject
    AntreanService service;

    @Inject
    AuditService audit;

    @Inject
    Idempotensi idempotensi;

    @Inject
    KunjunganService kunjunganService;

    @Inject
    TagihanService tagihanService;

    @Context
    ContainerRequestContext request;

    /** POST /api/antrean -> ambil nomor antrean */    @POST
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN})
    public Response ambilNomor(@NotNull(message = "Body request wajib diisi") @Valid AntreanRequest req) {
        Idempotensi.Hasil hasil = idempotensi.jalankan(request, Idempotensi.json(req), () -> {
            Antrean a = service.ambilNomor(req);
            audit.catat(aktor(), Aksi.CREATE, "antrean", a.getKodeBooking(),
                    "Antrean " + a.getNomorAntrean() + " untuk pasien " + a.getPasien().getNoRm());
            samarkan(a);
            return new Idempotensi.Hasil(201, Idempotensi.json(ApiResponse.created(a)));
        });
        return Response.status(hasil.status()).type(MediaType.APPLICATION_JSON)
                .entity(hasil.body()).build();
    }

    /** GET /api/antrean?tanggal=2026-12-08&poli=INT&status=MENUNGGU */
    @GET
    public ApiResponse<List<Antrean>> daftar(@QueryParam("tanggal") String tanggal,
                                             @QueryParam("poli") String poli,
                                             @QueryParam("status") String status) {
        List<Antrean> hasil = service.daftar(parseTanggal(tanggal), poli, parseStatus(status));
        hasil.forEach(this::samarkan);
        return ApiResponse.ok(hasil);
    }

    /** GET /api/antrean/ringkasan?tanggal=2026-12-08 -> data dashboard */
    @GET
    @Path("/ringkasan")
    public ApiResponse<List<RingkasanPoli>> ringkasan(@QueryParam("tanggal") String tanggal) {
        return ApiResponse.ok(service.ringkasan(parseTanggal(tanggal)));
    }

    @GET
    @Path("/{kodeBooking}")
    public ApiResponse<Antrean> ambil(@PathParam("kodeBooking") String kodeBooking) {
        Antrean a = service.ambil(kodeBooking);
        samarkan(a);
        return ApiResponse.ok(a);
    }

    /** PATCH /api/antrean/{kodeBooking}/status  body: {"status":"DIPANGGIL"} */
    @PATCH
    @Path("/{kodeBooking}/status")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN,
                       IdentitasPetugas.Peran.DOKTER, IdentitasPetugas.Peran.PERAWAT})
    public ApiResponse<Antrean> ubahStatus(@PathParam("kodeBooking") String kodeBooking,
                                           @NotNull(message = "Body request wajib diisi") @Valid UbahStatusRequest req) {
        Antrean a = service.ubahStatus(kodeBooking, req.status());
        audit.catat(aktor(), Aksi.UPDATE, "antrean", kodeBooking,
                "Status antrean diubah menjadi " + a.getStatus());
        samarkan(a);
        return ApiResponse.ok(a);
    }

    /** GET /api/antrean/{kodeBooking}/kunjungan -> catatan klinis kunjungan ini. */
    @GET
    @Path("/{kodeBooking}/kunjungan")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.DOKTER,
                       IdentitasPetugas.Peran.PERAWAT, IdentitasPetugas.Peran.PENDAFTARAN})
    public ApiResponse<Kunjungan> kunjungan(@PathParam("kodeBooking") String kodeBooking) {
        Kunjungan k = kunjunganService.cariUntukAntrean(kodeBooking);
        samarkan(k.getPasien());
        return ApiResponse.ok(k);
    }

    /** PATCH /api/antrean/{kodeBooking}/kunjungan -> tutup kunjungan (hanya klinis). */
    @PATCH
    @Path("/{kodeBooking}/kunjungan")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.DOKTER,
                       IdentitasPetugas.Peran.PERAWAT})
    public ApiResponse<Kunjungan> tutupKunjungan(@PathParam("kodeBooking") String kodeBooking,
                                                 @Valid TutupKunjunganRequest req) {
        Kunjungan k = kunjunganService.tutup(kodeBooking, req);
        audit.catat(aktor(), Aksi.UPDATE, "kunjungan", kodeBooking,
                "Kunjungan ditutup dengan diagnosis " + k.getDiagnosis());
        samarkan(k.getPasien());
        return ApiResponse.ok(k);
    }

    /** POST /api/antrean/{kodeBooking}/kunjungan/resep -> tulis satu baris obat. */
    @POST
    @Path("/{kodeBooking}/kunjungan/resep")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.DOKTER,
                       IdentitasPetugas.Peran.PERAWAT})
    public Response tambahResep(@PathParam("kodeBooking") String kodeBooking,
                                @NotNull(message = "Body request wajib diisi") @Valid ResepRequest req) {
        Resep r = kunjunganService.tambahResep(kodeBooking, req);
        audit.catat(aktor(), Aksi.CREATE, "resep", kodeBooking,
                "Resep " + r.getObat() + " " + r.getDosis() + " x" + r.getJumlah());
        return Response.status(201).type(MediaType.APPLICATION_JSON)
                .entity(ApiResponse.created(r)).build();
    }

    /** GET /api/antrean/{kodeBooking}/kunjungan/resep -> daftar obat kunjungan. */
    @GET
    @Path("/{kodeBooking}/kunjungan/resep")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.DOKTER,
                       IdentitasPetugas.Peran.PERAWAT})
    public ApiResponse<List<Resep>> daftarResep(@PathParam("kodeBooking") String kodeBooking) {
        return ApiResponse.ok(kunjunganService.daftarResep(kodeBooking));
    }

    /** GET /api/antrean/{kodeBooking}/kunjungan/tagihan -> total biaya kunjungan. */
    @GET
    @Path("/{kodeBooking}/kunjungan/tagihan")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN,
                       IdentitasPetugas.Peran.MANAJEMEN})
    public ApiResponse<Tagihan> tagihan(@PathParam("kodeBooking") String kodeBooking) {
        return ApiResponse.ok(tagihanService.ambil(kodeBooking));
    }

    /** POST /api/antrean/{kodeBooking}/kunjungan/tagihan -> tambah baris biaya. */
    @POST
    @Path("/{kodeBooking}/kunjungan/tagihan")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN})
    public Response tambahBiaya(@PathParam("kodeBooking") String kodeBooking,
                                @NotNull(message = "Body request wajib diisi") @Valid TagihanItemRequest req) {
        Tagihan t = tagihanService.tambahItem(kodeBooking, req);
        audit.catat(aktor(), Aksi.UPDATE, "tagihan", kodeBooking,
                "Biaya " + req.keterangan() + " Rp" + req.harga());
        return Response.status(201).type(MediaType.APPLICATION_JSON)
                .entity(ApiResponse.created(t)).build();
    }

    /** PATCH /api/antrean/{kodeBooking}/kunjungan/tagihan -> lunasi tagihan. */
    @PATCH
    @Path("/{kodeBooking}/kunjungan/tagihan")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN})
    public ApiResponse<Tagihan> bayarTagihan(@PathParam("kodeBooking") String kodeBooking,
                                             @NotNull(message = "Body request wajib diisi")
                                             @Valid BayarTagihanRequest req) {
        Tagihan t = tagihanService.bayar(kodeBooking, req);
        audit.catat(aktor(), Aksi.UPDATE, "tagihan", kodeBooking, "Tagihan dilunasi");
        return ApiResponse.ok(t);
    }

    /** PII hanya disamarkan untuk peran yang tidak memerlukannya (lihat IdentitasPetugas). */
    private void samarkan(Antrean a) {
        samarkan(a.getPasien());
    }

    private void samarkan(Pasien p) {
        IdentitasPetugas id = AuthFilter.identitas(request);
        p.samarkanPii(id == null || !id.bolehLihatPii());
    }

    private String aktor() {
        IdentitasPetugas id = AuthFilter.identitas(request);
        return id == null ? "sistem" : id.username();
    }

    private static LocalDate parseTanggal(String s) {
        if (s == null || s.isBlank()) return LocalDate.now();
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("Format tanggal harus yyyy-MM-dd");
        }
    }

    private static Status parseStatus(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Status.valueOf(s.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Status tidak dikenal: " + s);
        }
    }
}
