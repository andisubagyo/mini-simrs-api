package id.portofolio.simrs.config;

import id.portofolio.simrs.dto.ApiResponse;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/** Menjalankan aturan {@link BolehDiaksesOleh}. Harus setelah AuthFilter. */
@Priority(Priorities.AUTHORIZATION)
public class PeranFilter implements ContainerRequestFilter {

    @Context
    ResourceInfo info;

    @Override
    public void filter(ContainerRequestContext ctx) {
        BolehDiaksesOleh aturan = info.getResourceMethod() == null
                ? null : info.getResourceMethod().getAnnotation(BolehDiaksesOleh.class);
        if (aturan == null && info.getResourceClass() != null) {
            aturan = info.getResourceClass().getAnnotation(BolehDiaksesOleh.class);
        }
        if (aturan == null) return;

        IdentitasPetugas id = AuthFilter.identitas(ctx);
        if (id == null) {
            ctx.abortWith(Response.status(401).type(MediaType.APPLICATION_JSON)
                    .entity(ApiResponse.error(401, "Belum terautentikasi")).build());
            return;
        }
        for (IdentitasPetugas.Peran boleh : aturan.value()) {
            if (boleh == id.peran()) return;
        }
        ctx.abortWith(Response.status(403).type(MediaType.APPLICATION_JSON)
                .entity(ApiResponse.error(403,
                        "Peran " + id.peran() + " tidak berhak mengakses endpoint ini"))
                .build());
    }
}
