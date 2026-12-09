package id.portofolio.simrs.resource;

import id.portofolio.simrs.config.AuthFilter;
import id.portofolio.simrs.config.BolehDiaksesOleh;
import id.portofolio.simrs.config.IdentitasPetugas;
import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.dto.KonfirmasiPendaftaranRequest;
import id.portofolio.simrs.dto.OpsiJadwal;
import id.portofolio.simrs.dto.PendaftaranOnlineRequest;
import id.portofolio.simrs.dto.PendaftaranPublikView;
import id.portofolio.simrs.dto.TolakPendaftaranRequest;
import id.portofolio.simrs.entity.PendaftaranOnline;
import id.portofolio.simrs.service.ApiException;
import id.portofolio.simrs.service.PendaftaranOnlineService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;

/**
 * Pendaftaran online. Tiga endpoint pertama publik (tanpa kredensial) dan hanya
 * mengembalikan data tersamar; sisanya untuk petugas pendaftaran.
 */
@Path("/pendaftaran-online")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PendaftaranOnlineResource {

    @Inject
    PendaftaranOnlineService service;

    @Context
    ContainerRequestContext request;

    /** Publik: ajukan permintaan daftar online. */
    @POST
    public Response ajukan(@NotNull(message = "Body request wajib diisi") @Valid PendaftaranOnlineRequest req) {
        PendaftaranOnline p = service.ajukan(req);
        return Response.status(201).type(MediaType.APPLICATION_JSON)
                .entity(ApiResponse.created(PendaftaranPublikView.dari(p))).build();
    }

    /** Publik: pilihan sesi tujuh hari ke depan. */
    @GET
    @Path("/opsi")
    public ApiResponse<List<OpsiJadwal>> opsi() {
        return ApiResponse.ok(service.opsi());
    }

    /** Publik: cek status berdasarkan kode (data pribadi disamarkan). */
    @GET
    @Path("/{kode}")
    public ApiResponse<PendaftaranPublikView> cek(@PathParam("kode") String kode) {
        return ApiResponse.ok(service.lihatPublik(kode));
    }

    /** Petugas: daftar permintaan, opsional per status/tanggal. */
    @GET
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN})
    public ApiResponse<List<PendaftaranOnline>> daftar(@QueryParam("status") String status,
                                                       @QueryParam("tanggal") String tanggal) {
        PendaftaranOnline.Status s = null;
        if (status != null && !status.isBlank()) {
            try {
                s = PendaftaranOnline.Status.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("Status harus MENUNGGU_KONFIRMASI, DIKONFIRMASI, atau DITOLAK");
            }
        }
        return ApiResponse.ok(service.daftar(s, JadwalResource.parse(tanggal)));
    }

    /** Petugas: konfirmasi jadi antrean. 201 bila baru, 200 bila sudah dikonfirmasi sebelumnya. */
    @POST
    @Path("/{kode}/konfirmasi")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN})
    public Response konfirmasi(@PathParam("kode") String kode, @Valid KonfirmasiPendaftaranRequest req) {
        var hasil = service.konfirmasi(kode, req == null ? null : req.noRm(), aktor());
        ApiResponse<?> isi = hasil.baru() ? ApiResponse.created(hasil.antrean()) : ApiResponse.ok(hasil.antrean());
        return Response.status(hasil.baru() ? 201 : 200).type(MediaType.APPLICATION_JSON).entity(isi).build();
    }

    /** Petugas: tolak dengan alasan. */
    @POST
    @Path("/{kode}/tolak")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN})
    public ApiResponse<PendaftaranPublikView> tolak(@PathParam("kode") String kode,
                                                    @NotNull(message = "Body request wajib diisi") @Valid TolakPendaftaranRequest req) {
        return ApiResponse.ok(PendaftaranPublikView.dari(service.tolak(kode, req.alasan(), aktor())));
    }

    private String aktor() {
        IdentitasPetugas id = AuthFilter.identitas(request);
        return id == null ? "sistem" : id.username();
    }
}
