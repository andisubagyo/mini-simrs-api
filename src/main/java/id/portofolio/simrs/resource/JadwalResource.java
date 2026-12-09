package id.portofolio.simrs.resource;

import id.portofolio.simrs.config.AuthFilter;
import id.portofolio.simrs.config.BolehDiaksesOleh;
import id.portofolio.simrs.config.IdentitasPetugas;
import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.dto.MasterRequest.MasterDokterRequest;
import id.portofolio.simrs.dto.MasterRequest.MasterJadwalRequest;
import id.portofolio.simrs.entity.Dokter;
import id.portofolio.simrs.entity.JadwalDokter;
import id.portofolio.simrs.service.ApiException;
import id.portofolio.simrs.service.JadwalService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Data master dokter & jadwal praktik. */
@Path("/")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class JadwalResource {

    @Inject
    JadwalService service;

    @Context
    ContainerRequestContext request;

    @Path("/dokter")
    @GET
    public ApiResponse<List<Dokter>> dokter() {
        return ApiResponse.ok(service.semuaDokter());
    }

    @Path("/dokter/{kode}")
    @GET
    public ApiResponse<Dokter> detailDokter(@PathParam("kode") String kode) {
        return ApiResponse.ok(service.dokterWajib(kode));
    }

    /** Semua sesi praktik satu dokter (Senin..Minggu). */
    @Path("/dokter/{kode}/jadwal")
    @GET
    public ApiResponse<List<JadwalDokter>> jadwalDokter(@PathParam("kode") String kode) {
        return ApiResponse.ok(service.jadwalDokter(kode));
    }

    @Path("/dokter")
    @POST
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
    public Response tambahDokter(@NotNull(message = "Body request wajib diisi") @Valid MasterDokterRequest req) {
        return dibuat(service.tambahDokter(req, aktor()));
    }

    @Path("/dokter/{kode}")
    @PUT
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
    public ApiResponse<Dokter> ubahDokter(@PathParam("kode") String kode,
                                          @NotNull(message = "Body request wajib diisi") @Valid MasterDokterRequest req) {
        return ApiResponse.ok(service.ubahDokter(kode, req, aktor()));
    }

    /** Menonaktifkan dokter (riwayat antrean tetap utuh). */
    @Path("/dokter/{kode}")
    @DELETE
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
    public ApiResponse<Object> nonaktifkanDokter(@PathParam("kode") String kode) {
        service.nonaktifkanDokter(kode, aktor());
        return ApiResponse.ok(null);
    }

    @Path("/jadwal")
    @POST
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
    public Response tambahJadwal(@NotNull(message = "Body request wajib diisi") @Valid MasterJadwalRequest req) {
        return dibuat(service.tambahJadwal(req, aktor()));
    }

    @Path("/jadwal/{id}")
    @PUT
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
    public ApiResponse<JadwalDokter> ubahJadwal(@PathParam("id") Long id,
                                                @NotNull(message = "Body request wajib diisi") @Valid MasterJadwalRequest req) {
        return ApiResponse.ok(service.ubahJadwal(id, req, aktor()));
    }

    @Path("/jadwal/{id}")
    @DELETE
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
    public ApiResponse<Object> hapusJadwal(@PathParam("id") Long id) {
        service.hapusJadwal(id, aktor());
        return ApiResponse.ok(null);
    }

    private static Response dibuat(Object isi) {
        return Response.status(201).type(MediaType.APPLICATION_JSON).entity(ApiResponse.created(isi)).build();
    }

    private String aktor() {
        IdentitasPetugas id = AuthFilter.identitas(request);
        return id == null ? "sistem" : id.username();
    }

    /** GET /api/jadwal?tanggal=2026-12-14 */
    @Path("/jadwal")
    @GET
    public ApiResponse<List<JadwalDokter>> jadwal(@QueryParam("tanggal") String tanggal) {
        return ApiResponse.ok(service.daftar(parse(tanggal)));
    }

    static LocalDate parse(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("Format tanggal harus yyyy-MM-dd");
        }
    }
}
