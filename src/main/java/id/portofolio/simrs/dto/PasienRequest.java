package id.portofolio.simrs.dto;

import id.portofolio.simrs.entity.Pasien.JenisKelamin;
import jakarta.validation.constraints.*;
import java.time.LocalDate;

/** Body request untuk tambah / ubah pasien, lengkap dengan validasi (Bean Validation). */
public record PasienRequest(
        @NotBlank(message = "NIK wajib diisi")
        @Pattern(regexp = "\\d{16}", message = "NIK harus 16 digit angka")
        String nik,

        @Pattern(regexp = "\\d{13}", message = "Nomor BPJS harus 13 digit angka")
        String noBpjs,

        @NotBlank(message = "Nama wajib diisi")
        @Size(max = 100, message = "Nama maksimal 100 karakter")
        String nama,

        @NotNull(message = "Jenis kelamin wajib diisi (L/P)")
        JenisKelamin jenisKelamin,

        @NotNull(message = "Tanggal lahir wajib diisi (format yyyy-MM-dd)")
        @PastOrPresent(message = "Tanggal lahir tidak boleh di masa depan")
        LocalDate tanggalLahir,

        @Size(max = 255)
        String alamat,

        @Pattern(regexp = "08\\d{8,11}", message = "Nomor HP harus diawali 08 dan 10-13 digit")
        String noHp
) { }
