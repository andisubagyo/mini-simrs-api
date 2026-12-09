package id.portofolio.simrs.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TolakPendaftaranRequest(
        @NotBlank(message = "Alasan penolakan wajib diisi")
        @Size(max = 255, message = "Alasan maksimal 255 karakter")
        String alasan
) { }
