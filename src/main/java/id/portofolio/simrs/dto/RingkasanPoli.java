package id.portofolio.simrs.dto;

/** Ringkasan antrean per poli untuk dashboard manajemen. */
public record RingkasanPoli(
        String kodePoli,
        String namaPoli,
        int kuota,
        long totalAntrean,
        long sisaKuota,
        long menunggu,
        long sedangDilayani,
        long selesai,
        long batal,
        String antreanTerakhirDipanggil
) { }
