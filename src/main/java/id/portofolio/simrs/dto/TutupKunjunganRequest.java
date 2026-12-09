package id.portofolio.simrs.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Catatan klinis saat menutup kunjungan.
 * <p>Diagnosis memakai kode ICD-10 (huruf besar + angka, opsional titik),
 * mis. A91, J06.9, I10. Validasi di sini menjaga data bisa dipakai untuk
 * pelaporan dan klaim.</p>
 */
public record TutupKunjunganRequest(
        @Size(max = 500, message = "Keluhan maksimal 500 karakter")
        String keluhan,

        @Pattern(regexp = "[A-Z][0-9]{2}(\\.[0-9A-Z]{1,4})?",
                message = "Diagnosis harus kode ICD-10, mis. A91 atau J06.9")
        String diagnosis,

        @Size(max = 1000, message = "Catatan maksimal 1000 karakter")
        String catatan
) { }
