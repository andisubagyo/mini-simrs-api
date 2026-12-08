package id.portofolio.simrs.dto;

import id.portofolio.simrs.entity.Antrean.Status;
import jakarta.validation.constraints.NotNull;

public record UbahStatusRequest(
        @NotNull(message = "Status wajib diisi (DIPANGGIL/DILAYANI/SELESAI/BATAL/MENUNGGU)")
        Status status
) { }
