package id.portofolio.simrs.dto;

/**
 * Pilihan sesi untuk form pendaftaran online. Sengaja tanpa SIP/data internal dokter.
 * Poli yang belum punya jadwal ditawarkan dengan {@code jadwalId}/dokter/jam kosong.
 */
public record OpsiJadwal(String kodePoli, String namaPoli, String kodeDokter, String namaDokter,
                         Long jadwalId, String tanggal, String hari, String jam, int kuota) { }
