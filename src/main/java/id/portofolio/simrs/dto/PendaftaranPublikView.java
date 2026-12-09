package id.portofolio.simrs.dto;

import id.portofolio.simrs.entity.PendaftaranOnline;

/** Tampilan permintaan untuk publik: semua data pribadi sudah disamarkan. */
public record PendaftaranPublikView(
        String kode, String status, String poli, String dokter, String tanggal, String jam,
        String nama, String nik, String noBpjs, String noHp, String nomorAntrean, String alasanTolak) {

    public static PendaftaranPublikView dari(PendaftaranOnline p) {
        var j = p.getJadwal();
        return new PendaftaranPublikView(
                p.getKode(), p.getStatus().name(), p.getPoli().getNama(),
                j == null ? null : j.getDokter().getNama(),
                p.getTanggal().toString(),
                j == null ? null : j.getJam(),
                p.getNama(), samar(p.getNik(), 4), samar(p.getNoBpjs(), 4), samar(p.getNoHp(), 3),
                p.getAntrean() == null ? null : p.getAntrean().getNomorAntrean(),
                p.getAlasanTolak());
    }

    /** Tampak {@code tampakDepan} karakter pertama, sisanya bintang. */
    static String samar(String nilai, int tampakDepan) {
        if (nilai == null || nilai.isBlank()) return nilai;
        int depan = Math.min(tampakDepan, nilai.length() / 2);
        return nilai.substring(0, depan) + "*".repeat(nilai.length() - depan);
    }
}
