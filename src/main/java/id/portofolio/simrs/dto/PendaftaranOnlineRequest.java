package id.portofolio.simrs.dto;

import id.portofolio.simrs.entity.Pasien.JenisKelamin;
import id.portofolio.simrs.entity.PendaftaranOnline.Penjamin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Pengajuan pendaftaran online dari pasien (endpoint publik, tanpa login). */
public record PendaftaranOnlineRequest(
        @NotBlank(message = "Nama wajib diisi")
        @Size(max = 100, message = "Nama maksimal 100 karakter")
        String nama,

        @NotBlank(message = "NIK wajib diisi")
        @Pattern(regexp = "\\d{16}", message = "NIK harus 16 digit angka")
        String nik,

        @Pattern(regexp = "\\d{13}", message = "Nomor BPJS harus 13 digit angka")
        String noBpjs,

        @Pattern(regexp = "08\\d{8,11}", message = "Nomor HP harus diawali 08 dan 10-13 digit")
        String noHp,

        @NotNull(message = "Jenis kelamin wajib diisi (L/P)")
        JenisKelamin jenisKelamin,

        @NotNull(message = "Tanggal lahir wajib diisi (format yyyy-MM-dd)")
        @PastOrPresent(message = "Tanggal lahir tidak boleh di masa depan")
        LocalDate tanggalLahir,

        @NotBlank(message = "Kode poli wajib diisi")
        String kodePoli,

        /** Sesi dokter; wajib bila poli punya jadwal. */
        Long jadwalId,

        @NotNull(message = "Tanggal kunjungan wajib diisi (format yyyy-MM-dd)")
        LocalDate tanggal,

        @NotBlank(message = "Keluhan wajib diisi")
        @Size(max = 500, message = "Keluhan maksimal 500 karakter")
        String keluhan,

        @NotNull(message = "Penjamin wajib diisi (TUNAI/BPJS/ASURANSI)")
        Penjamin penjamin,

        @Size(max = 30, message = "Nomor polis maksimal 30 karakter")
        String nomorPolis
) { }
