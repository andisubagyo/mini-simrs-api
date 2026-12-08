package id.portofolio.simrs.resource;

import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.dto.PasienRequest;
import id.portofolio.simrs.entity.Pasien;
import id.portofolio.simrs.service.PasienService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import jakarta.ws.rs.core.Context;
import java.util.List;

@Path("/pasien")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PasienResource {

    @Inject
    PasienService service;

    /** GET /api/pasien?q=budi&halaman=1&ukuran=20 */
    @GET
    public ApiResponse<List<Pasien>> cari(@QueryParam("q") String q,
                                          @QueryParam("halaman") @DefaultValue("1") @Min(1) int halaman,
                                          @QueryParam("ukuran") @DefaultValue("20") @Min(1) @Max(100) int ukuran) {
        return ApiResponse.ok(service.cari(q, halaman, ukuran));
    }

    @GET
    @Path("/{noRm}")
    public ApiResponse<Pasien> ambil(@PathParam("noRm") String noRm) {
        return ApiResponse.ok(service.ambil(noRm));
    }

    @POST
    public Response tambah(@NotNull(message = "Body request wajib diisi") @Valid PasienRequest req,
                           @Context UriInfo uri) {
        Pasien p = service.tambah(req);
        return Response.created(uri.getAbsolutePathBuilder().path(p.getNoRm()).build())
                .entity(ApiResponse.created(p)).build();
    }

    @PUT
    @Path("/{noRm}")
    public ApiResponse<Pasien> ubah(@PathParam("noRm") String noRm,
                                    @NotNull(message = "Body request wajib diisi") @Valid PasienRequest req) {
        return ApiResponse.ok(service.ubah(noRm, req));
    }

    @DELETE
    @Path("/{noRm}")
    public ApiResponse<Object> hapus(@PathParam("noRm") String noRm) {
        service.hapus(noRm);
        return ApiResponse.ok(null);
    }
}
