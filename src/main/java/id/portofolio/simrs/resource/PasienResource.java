package id.portofolio.simrs.resource;

import id.portofolio.simrs.config.AuthFilter;
import id.portofolio.simrs.config.BolehDiaksesOleh;
import id.portofolio.simrs.config.Idempotensi;
import id.portofolio.simrs.config.IdentitasPetugas;
import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.dto.PasienRequest;
import id.portofolio.simrs.entity.Pasien;
import id.portofolio.simrs.service.ApiException;
import id.portofolio.simrs.service.AuditService;
import id.portofolio.simrs.service.KunjunganService;
import id.portofolio.simrs.service.PasienService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.util.List;

@Path("/pasien")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PasienResource {

    @Inject
    PasienService service;

    @Inject
    AuditService audit;

    @Inject
    Idempotensi idempotensi;

    @Inject
    KunjunganService kunjunganService;

    @Context
    ContainerRequestContext request;

    /** GET /api/pasien?q=budi&halaman=1&ukuran=20 */
    @GET
    public ApiResponse<List<Pasien>> cari(@QueryParam("q") String q,
                                          @QueryParam("halaman") @DefaultValue("1") @Min(1) int halaman,
                                          @QueryParam("ukuran") @DefaultValue("20") @Min(1) @Max(100) int ukuran) {
        List<Pasien> hasil = service.cari(q, halaman, ukuran);
        hasil.forEach(this::samarkan);
        return ApiResponse.ok(hasil);
    }

    @GET
    @Path("/{noRm}")
    public ApiResponse<Pasien> ambil(@PathParam("noRm") String noRm) {
        Pasien p = service.ambil(noRm);
        samarkan(p);
        return ApiResponse.ok(p);
    }

    @POST
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN})
    public Response tambah(@NotNull(message = "Body request wajib diisi") @Valid PasienRequest req,
                           @Context UriInfo uri) {
        Idempotensi.Hasil hasil = idempotensi.jalankan(request, Idempotensi.json(req), () -> {
            Pasien p = service.tambah(req);
            audit.catat(aktor(), id.portofolio.simrs.entity.AuditLog.Aksi.CREATE, "pasien",
                    p.getNoRm(), "Pendaftaran pasien baru: " + p.getNama());
            samarkan(p);
            return new Idempotensi.Hasil(201, Idempotensi.json(
                    ApiResponse.created(p)));
        });
        return Response.status(hasil.status()).type(MediaType.APPLICATION_JSON)
                .entity(hasil.body()).build();
    }

    @PUT
    @Path("/{noRm}")
    public ApiResponse<Pasien> ubah(@PathParam("noRm") String noRm,
                                    @NotNull(message = "Body request wajib diisi") @Valid PasienRequest req) {
        Pasien p = service.ubah(noRm, req);
        audit.catat(aktor(), id.portofolio.simrs.entity.AuditLog.Aksi.UPDATE, "pasien",
                noRm, "Data pasien diubah");
        samarkan(p);
        return ApiResponse.ok(p);
    }

    @DELETE
    @Path("/{noRm}")
    public ApiResponse<Object> hapus(@PathParam("noRm") String noRm) {
        service.hapus(noRm);
        audit.catat(aktor(), id.portofolio.simrs.entity.AuditLog.Aksi.DELETE, "pasien",
                noRm, "Pasien dihapus (belum punya riwayat antrean)");
        return ApiResponse.ok(null);
    }

    /** GET /api/pasien/{noRm}/kunjungan -> riwayat kunjungan klinis. */
    @GET
    @Path("/{noRm}/kunjungan")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.DOKTER,
                       IdentitasPetugas.Peran.PERAWAT})
    public ApiResponse<List<id.portofolio.simrs.entity.Kunjungan>> kunjungan(@PathParam("noRm") String noRm) {
        List<id.portofolio.simrs.entity.Kunjungan> hasil = kunjunganService.riwayat(noRm);
        hasil.forEach(k -> samarkan(k.getPasien()));
        return ApiResponse.ok(hasil);
    }

    /** Peran manajemen hanya perlu melihat data agregat, bukan PII penuh. */
    private void samarkan(Pasien p) {
        IdentitasPetugas id = AuthFilter.identitas(request);
        p.samarkanPii(id == null || !id.bolehLihatPii());
    }

    private String aktor() {
        IdentitasPetugas id = AuthFilter.identitas(request);
        return id == null ? "sistem" : id.username();
    }
}

