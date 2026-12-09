package id.portofolio.simrs.resource;

import id.portofolio.simrs.config.AuthFilter;
import id.portofolio.simrs.config.BolehDiaksesOleh;
import id.portofolio.simrs.config.IdentitasPetugas;
import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.dto.MasterRequest.MasterPoliRequest;
import id.portofolio.simrs.entity.Poli;
import id.portofolio.simrs.service.AntreanService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;

@Path("/poli")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PoliResource {

    @Inject
    AntreanService service;

    @Context
    ContainerRequestContext request;

    @POST
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
    public Response tambah(@NotNull(message = "Body request wajib diisi") @Valid MasterPoliRequest req) {
        return Response.status(201).type(MediaType.APPLICATION_JSON)
                .entity(ApiResponse.created(service.tambahPoli(req, aktor()))).build();
    }

    @PUT
    @Path("/{kode}")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
    public ApiResponse<Poli> ubah(@PathParam("kode") String kode,
                                  @NotNull(message = "Body request wajib diisi") @Valid MasterPoliRequest req) {
        return ApiResponse.ok(service.ubahPoli(kode, req, aktor()));
    }

    @DELETE
    @Path("/{kode}")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN})
    public ApiResponse<Object> hapus(@PathParam("kode") String kode) {
        service.hapusPoli(kode, aktor());
        return ApiResponse.ok(null);
    }

    private String aktor() {
        IdentitasPetugas id = AuthFilter.identitas(request);
        return id == null ? "sistem" : id.username();
    }

    @GET
    public ApiResponse<List<Poli>> semua() {
        return ApiResponse.ok(service.semuaPoli());
    }
}
