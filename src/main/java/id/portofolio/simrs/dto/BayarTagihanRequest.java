package id.portofolio.simrs.dto;

import jakarta.validation.constraints.NotNull;

/** Melunasi tagihan; hanya menerima lunas=true (pembatalan pembayaran tidak didukung). */
public record BayarTagihanRequest(
        @NotNull(message = "Field lunas wajib diisi")
        Boolean lunas
) { }
