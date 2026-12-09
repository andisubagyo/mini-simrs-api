package id.portofolio.simrs.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalTime;

/** Isian tulis data master (khusus ADMIN): dokter, jadwal, poli. */
public final class MasterRequest {

    private MasterRequest() { }

    public record MasterDokterRequest(
            @NotBlank(message = "Kode dokter wajib diisi")
            @Size(max = 10, message = "Kode dokter maksimal 10 karakter")
            String kodeDokter,

            @NotBlank(message = "Nama dokter wajib diisi")
            @Size(max = 100, message = "Nama dokter maksimal 100 karakter")
            String nama,

            @Size(max = 60, message = "Spesialisasi maksimal 60 karakter")
            String spesialisasi,

            @Size(max = 30, message = "Nomor SIP maksimal 30 karakter")
            String noSip,

            Boolean aktif
    ) { }

    /** {@code kodeDokter} dipakai (bukan id) karena id internal dokter tidak dibuka ke API. */
    public record MasterJadwalRequest(
            @NotBlank(message = "Kode dokter wajib diisi")
            String kodeDokter,

            @NotBlank(message = "Kode poli wajib diisi")
            String poliKode,

            @NotNull(message = "Hari wajib diisi")
            DayOfWeek hari,

            @NotNull(message = "Jam mulai wajib diisi")
            LocalTime jamMulai,

            @NotNull(message = "Jam selesai wajib diisi")
            LocalTime jamSelesai,

            @Positive(message = "Kuota harus lebih dari 0")
            int kuota
    ) { }

    /** {@code kode} wajib saat membuat poli baru; diabaikan saat mengubah (kode ada di path). */
    public record MasterPoliRequest(
            @Size(max = 3, message = "Kode poli maksimal 3 karakter")
            String kode,

            @NotBlank(message = "Nama poli wajib diisi")
            @Size(max = 50, message = "Nama poli maksimal 50 karakter")
            String nama,

            @Positive(message = "Kuota harian harus lebih dari 0")
            int kuotaHarian
    ) { }
}
