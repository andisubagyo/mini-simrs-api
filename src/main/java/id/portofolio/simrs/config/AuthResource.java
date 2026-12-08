package id.portofolio.simrs.config;

import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.dto.AuthDto;
import id.portofolio.simrs.service.PetugasService;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/** Endpoint login petugas: POST /api/auth/login (tanpa API key, tanpa token). */
@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AuthResource {

    @Inject
    PetugasService petugas;

    @Inject
    TokenService token;

    @POST
    @Path("/login")
    public Response login(@NotNull(message = "Body request wajib diisi") @Valid AuthDto.LoginRequest req) {
        IdentitasPetugas id = petugas.masuk(req.username(), req.password());
        if (id == null) {
            return Response.status(401).type(MediaType.APPLICATION_JSON)
                    .entity(ApiResponse.error(401, "Username atau kata sandi salah"))
                    .build();
        }
        String jwt = token.buat(id);
        return Response.ok(ApiResponse.ok(
                new AuthDto.LoginResponse(jwt, token.umurDetik(), AuthDto.PetugasInfo.dari(id)))).build();
    }

    /** Konfigurasi token, dibind dari AppConfig agar resource tidak perlu tahu rahasianya. */
    public static class TokenService {
        private final String rahasia;
        private final long umurDetik;

        public TokenService(String rahasia, long umurDetik) {
            this.rahasia = rahasia;
            this.umurDetik = umurDetik;
        }

        String buat(IdentitasPetugas id) {
            return Jwt.buat(id, rahasia, umurDetik);
        }

        public long umurDetik() {
            return umurDetik;
        }

        String rahasia() {
            return rahasia;
        }
    }
}
