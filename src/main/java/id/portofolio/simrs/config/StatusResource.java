package id.portofolio.simrs.config;

import id.portofolio.simrs.dto.ApiResponse;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.time.LocalDateTime;
import java.util.Map;

/** Health check: GET /api/status (tanpa API key). */
@Path("/status")
@Produces(MediaType.APPLICATION_JSON)
public class StatusResource {

    @GET
    public ApiResponse<Map<String, Object>> status() {
        return ApiResponse.ok(Map.of(
                "aplikasi", "Mini SIMRS REST API",
                "versi", "1.0.0",
                "waktuServer", LocalDateTime.now().toString()));
    }
}
