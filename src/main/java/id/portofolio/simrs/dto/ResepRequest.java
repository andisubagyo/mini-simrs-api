package id.portofolio.simrs.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Satu baris obat yang diresepkan saat kunjungan berlangsung. */
public record ResepRequest(
        @NotBlank(message = "Nama obat wajib diisi")
        @Size(max = 150, message = "Nama obat maksimal 150 karakter")
        String obat,

        @NotBlank(message = "Dosis wajib diisi")
        @Size(max = 50, message = "Dosis maksimal 50 karakter")
        String dosis,

        @NotNull(message = "Jumlah wajib diisi")
        @Min(value = 1, message = "Jumlah minimal 1")
        Integer jumlah,

        @Size(max = 100, message = "Aturan pakai maksimal 100 karakter")
        String aturanPakai
) { }
