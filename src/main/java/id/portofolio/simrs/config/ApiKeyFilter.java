package id.portofolio.simrs.config;

import id.portofolio.simrs.dto.ApiResponse;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;

/**
 * Autentikasi sederhana lewat header X-Api-Key
 * (mirip web service BPJS yang mewajibkan header khusus di setiap request).
 */
@Provider
@Priority(Priorities.AUTHENTICATION)
public class ApiKeyFilter implements ContainerRequestFilter {

    public static final String HEADER = "X-Api-Key";
    private final String apiKey;

    public ApiKeyFilter(String apiKey) {
        this.apiKey = apiKey;
    }

    @Override
    public void filter(ContainerRequestContext ctx) {
        if (ctx.getUriInfo().getPath().equals("status")) return; // health check bebas akses
        String dikirim = ctx.getHeaderString(HEADER);
        if (dikirim == null || !dikirim.equals(apiKey)) {
            ctx.abortWith(Response.status(401)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(ApiResponse.error(401, "Header " + HEADER + " tidak ada atau tidak valid"))
                    .build());
        }
    }
}
