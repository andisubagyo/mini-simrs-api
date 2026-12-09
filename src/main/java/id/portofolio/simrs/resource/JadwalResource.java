package id.portofolio.simrs.resource;

import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.entity.Dokter;
import id.portofolio.simrs.entity.JadwalDokter;
import id.portofolio.simrs.service.ApiException;
import id.portofolio.simrs.service.JadwalService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Data master dokter & jadwal praktik. */
@Path("/")
@Produces(MediaType.APPLICATION_JSON)
public class JadwalResource {

    @Inject
    JadwalService service;

    @Path("/dokter")
    @GET
    public ApiResponse<List<Dokter>> dokter() {
        return ApiResponse.ok(service.semuaDokter());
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
