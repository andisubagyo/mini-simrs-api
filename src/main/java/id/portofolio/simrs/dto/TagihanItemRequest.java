package id.portofolio.simrs.dto;

import id.portofolio.simrs.entity.TagihanItem;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Satu baris biaya baru pada tagihan kunjungan. */
public record TagihanItemRequest(
        @NotBlank(message = "Keterangan wajib diisi")
        @Size(max = 150, message = "Keterangan maksimal 150 karakter")
        String keterangan,

        @NotNull(message = "Kategori wajib diisi")
        TagihanItem.Kategori kategori,

        @NotNull(message = "Harga wajib diisi")
        @Min(value = 0, message = "Harga tidak boleh negatif")
        Long harga
) { }
