package id.portofolio.simrs.dto;

/** Konfirmasi petugas; {@code noRm} opsional untuk memaksa pasien tertentu (harus cocok NIK-nya). */
public record KonfirmasiPendaftaranRequest(String noRm) { }
