package id.portofolio.simrs.config;

import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.entity.AuditLog;
import id.portofolio.simrs.service.AuditService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import java.util.List;

/** Jejak audit: GET /api/audit (khusus ADMIN). */
@Path("/audit")
@Produces(MediaType.APPLICATION_JSON)
@BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
public class AuditResource {

    @Inject
    AuditService service;

    @GET
    public ApiResponse<List<AuditLog>> daftar(@QueryParam("ukuran") int ukuran) {
        return ApiResponse.ok(service.daftar(ukuran == 0 ? 50 : ukuran));
    }
}
