package id.portofolio.simrs.config;

import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.service.Database;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Health check: GET /api/status (tanpa kredensial).
 * <p>Status bukan hanya "proses hidup": database ikut diperiksa dengan query
 * ringan. Bila database tidak terjangkau, jawab 503 agar load balancer /
 * monitoring tidak mengirim trafik ke instans yang tidak bisa melayani.</p>
 */
@Path("/status")
@Produces(MediaType.APPLICATION_JSON)
public class StatusResource {

    @Inject
    Database db;

    @GET
    public Response status() {
        String keadaanDb;
        try {
            db.tx(em -> em.createNativeQuery("select 1").getSingleResult());
            keadaanDb = "sehat";
        } catch (RuntimeException e) {
            keadaanDb = "terganggu";
        }

        Map<String, Object> isi = new LinkedHashMap<>();
        isi.put("aplikasi", "Mini SIMRS REST API");
        isi.put("versi", "1.0.0");
        isi.put("status", "sehat".equals(keadaanDb) ? "sehat" : "terganggu");
        isi.put("database", keadaanDb);
        isi.put("waktuServer", LocalDateTime.now().toString());

        return Response.status("sehat".equals(keadaanDb) ? 200 : 503)
                .type(MediaType.APPLICATION_JSON)
                .entity(ApiResponse.ok(isi))
                .build();
    }
}
