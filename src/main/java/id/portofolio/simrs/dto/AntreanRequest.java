package id.portofolio.simrs.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;

/** Body request untuk mengambil nomor antrean. */
public record AntreanRequest(
        @NotBlank(message = "Nomor rekam medis wajib diisi")
        String noRm,

        @NotBlank(message = "Kode poli wajib diisi")
        String kodePoli,

        @NotNull(message = "Tanggal periksa wajib diisi (format yyyy-MM-dd)")
        @FutureOrPresent(message = "Tanggal periksa tidak boleh tanggal yang sudah lewat")
        LocalDate tanggal,

        @NotBlank(message = "Jenis pasien wajib diisi (JKN/UMUM)")
        @Pattern(regexp = "JKN|UMUM", message = "Jenis pasien harus JKN atau UMUM")
        String jenisPasien,

        /** Sesi dokter. Wajib bila poli punya jadwal, diabaikan bila tidak. */
        Long jadwalId
) { }
