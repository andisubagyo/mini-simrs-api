package id.portofolio.simrs.dto;

import id.portofolio.simrs.config.IdentitasPetugas;
import jakarta.validation.constraints.NotBlank;

/** Request & respons autentikasi petugas. */
public final class AuthDto {

    private AuthDto() { }

    public record LoginRequest(
            @NotBlank(message = "Username wajib diisi") String username,
            @NotBlank(message = "Kata sandi wajib diisi") String password
    ) { }

    public record PetugasInfo(String username, String nama, IdentitasPetugas.Peran peran) {
        public static PetugasInfo dari(IdentitasPetugas id) {
            return new PetugasInfo(id.username(), id.nama(), id.peran());
        }
    }

    public record LoginResponse(String token, long berlakuDetik, PetugasInfo petugas) { }
}
