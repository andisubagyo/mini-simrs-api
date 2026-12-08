package id.portofolio.simrs.resource;

import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.entity.Poli;
import id.portofolio.simrs.service.AntreanService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;

@Path("/poli")
@Produces(MediaType.APPLICATION_JSON)
public class PoliResource {

    @Inject
    AntreanService service;

    @GET
    public ApiResponse<List<Poli>> semua() {
        return ApiResponse.ok(service.semuaPoli());
    }
}
