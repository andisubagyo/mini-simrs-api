package id.portofolio.simrs.config;

import io.swagger.v3.core.util.Json;
import io.swagger.v3.jaxrs2.Reader;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Dokumentasi OpenAPI 3 yang dibangkitkan dari anotasi JAX-RS pada resource,
 * sehingga endpoint baru otomatis muncul. Disajikan di {@code GET /api/openapi.json}
 * dan bisa langsung dicoba lewat Swagger UI di {@code /docs/}.
 * <p>Dokumentasi sengaja dapat dibuka tanpa kredensial; endpoint data tetap
 * terlindungi oleh {@link AuthFilter}.</p>
 */
@Path("/openapi.json")
@Produces(MediaType.APPLICATION_JSON)
public class OpenApiConfig {

    private final String dokumen;

    public OpenApiConfig(Collection<Class<?>> resource) {
        this.dokumen = bangun(resource);
    }

    @GET
    public Response ambil() {
        return Response.ok(dokumen, MediaType.APPLICATION_JSON).build();
    }

    /** Bangun sekali saat startup agar tiap permintaan tidak memindai ulang seluruh resource. */
    static String bangun(Collection<Class<?>> resource) {
        OpenAPI api = new Reader().read(new LinkedHashSet<>(resource));
        Info info = new Info()
                .title("Mini SIMRS REST API")
                .version("1.0.0")
                .description("""
                        REST API pendaftaran pasien, antrean poli, dan pelayanan rawat jalan.
                        Login lewat POST /auth/login lalu kirim header `Authorization: Bearer <token>`;
                        integrasi mesin memakai header `X-Api-Key`.
                        Respons data dibungkus `{"metadata": {"code": ..., "message": ...}, "response": ...}`;
                        endpoint FHIR mengembalikan sumber daya FHIR R4 apa adanya.""");
        api.setInfo(info);
        api.setServers(List.of(new Server().url("/api").description("Server aplikasi")));
        api.setComponents(new Components()
                .addSecuritySchemes("bearerAuth", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                        .description("Token dari POST /auth/login"))
                .addSecuritySchemes("apiKeyAuth", new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER)
                        .name("X-Api-Key")
                        .description("API key untuk integrasi mesin")));
        return Json.pretty(api);
    }
}
