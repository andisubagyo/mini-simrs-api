package id.portofolio.simrs.resource;

import id.portofolio.simrs.dto.AntreanRequest;
import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.dto.RingkasanPoli;
import id.portofolio.simrs.dto.UbahStatusRequest;
import id.portofolio.simrs.entity.Antrean;
import id.portofolio.simrs.entity.Antrean.Status;
import id.portofolio.simrs.service.AntreanService;
import id.portofolio.simrs.service.ApiException;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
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

    /** POST /api/antrean -> ambil nomor antrean */
    @POST
    public Response ambilNomor(@NotNull(message = "Body request wajib diisi") @Valid AntreanRequest req) {
        return Response.status(201).entity(ApiResponse.created(service.ambilNomor(req))).build();
    }

    /** GET /api/antrean?tanggal=2026-12-08&poli=INT&status=MENUNGGU */
    @GET
    public ApiResponse<List<Antrean>> daftar(@QueryParam("tanggal") String tanggal,
                                             @QueryParam("poli") String poli,
                                             @QueryParam("status") String status) {
        return ApiResponse.ok(service.daftar(parseTanggal(tanggal), poli, parseStatus(status)));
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
        return ApiResponse.ok(service.ambil(kodeBooking));
    }

    /** PATCH /api/antrean/{kodeBooking}/status  body: {"status":"DIPANGGIL"} */
    @PATCH
    @Path("/{kodeBooking}/status")
    public ApiResponse<Antrean> ubahStatus(@PathParam("kodeBooking") String kodeBooking,
                                           @NotNull(message = "Body request wajib diisi") @Valid UbahStatusRequest req) {
        return ApiResponse.ok(service.ubahStatus(kodeBooking, req.status()));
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
