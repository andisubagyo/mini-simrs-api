package id.portofolio.simrs.service;

import id.portofolio.simrs.dto.AntreanRequest;
import id.portofolio.simrs.dto.RingkasanPoli;
import id.portofolio.simrs.entity.Antrean;
import id.portofolio.simrs.entity.Antrean.Status;
import id.portofolio.simrs.entity.Pasien;
import id.portofolio.simrs.entity.Poli;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class AntreanService {

    private static final DateTimeFormatter KODE_TGL = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final Database db;

    @Inject
    public AntreanService(Database db) {
        this.db = db;
    }

    public List<Poli> semuaPoli() {
        return db.tx(em -> em.createQuery("select p from Poli p order by p.kode", Poli.class).getResultList());
    }

    /**
     * Ambil nomor antrean. Aturan bisnis:
     * 1. Pasien & poli harus ada.
     * 2. Pasien JKN wajib punya nomor BPJS.
     * 3. Satu pasien hanya boleh satu antrean aktif per poli per hari.
     * 4. Tidak boleh melebihi kuota harian poli.
     * Baris poli dikunci (pessimistic lock) agar dua pendaftaran bersamaan
     * tidak mendapat nomor antrean yang sama.
     */
    public Antrean ambilNomor(AntreanRequest req) {
        return db.tx(em -> {
            Pasien pasien = PasienService.cariWajib(em, req.noRm());
            Poli poli = em.find(Poli.class, req.kodePoli().toUpperCase(), LockModeType.PESSIMISTIC_WRITE);
            if (poli == null) throw ApiException.notFound("Poli " + req.kodePoli() + " tidak ditemukan");

            if ("JKN".equals(req.jenisPasien()) && pasien.getNoBpjs() == null) {
                throw ApiException.badRequest("Pasien JKN wajib memiliki nomor BPJS");
            }

            Long sudahAda = em.createQuery("""
                    select count(a) from Antrean a
                    where a.pasien = :ps and a.poli = :pl and a.tanggal = :t and a.status <> :batal""", Long.class)
                    .setParameter("ps", pasien).setParameter("pl", poli)
                    .setParameter("t", req.tanggal()).setParameter("batal", Status.BATAL)
                    .getSingleResult();
            if (sudahAda > 0) {
                throw ApiException.conflict("Pasien sudah terdaftar di " + poli.getNama() + " pada tanggal tersebut");
            }

            Long terpakai = em.createQuery("""
                    select count(a) from Antrean a
                    where a.poli = :pl and a.tanggal = :t and a.status <> :batal""", Long.class)
                    .setParameter("pl", poli).setParameter("t", req.tanggal())
                    .setParameter("batal", Status.BATAL).getSingleResult();
            if (terpakai >= poli.getKuotaHarian()) {
                throw ApiException.conflict("Kuota " + poli.getNama() + " pada tanggal tersebut sudah penuh");
            }

            Integer maks = em.createQuery("""
                    select coalesce(max(a.angkaAntrean), 0) from Antrean a
                    where a.poli = :pl and a.tanggal = :t""", Integer.class)
                    .setParameter("pl", poli).setParameter("t", req.tanggal()).getSingleResult();
            int angka = maks + 1;

            Antrean a = new Antrean();
            a.setPasien(pasien);
            a.setPoli(poli);
            a.setTanggal(req.tanggal());
            a.setJenisPasien(req.jenisPasien());
            a.setAngkaAntrean(angka);
            a.setNomorAntrean(String.format("%s-%03d", poli.getKode(), angka));
            a.setKodeBooking(req.tanggal().format(KODE_TGL) + poli.getKode() + String.format("%03d", angka));
            em.persist(a);
            return a;
        });
    }

    public List<Antrean> daftar(LocalDate tanggal, String kodePoli, Status status) {
        return db.tx(em -> em.createQuery("""
                select a from Antrean a join fetch a.pasien join fetch a.poli
                where a.tanggal = :t
                  and (:poli is null or a.poli.kode = :poli)
                  and (:status is null or a.status = :status)
                order by a.poli.kode, a.angkaAntrean""", Antrean.class)
                .setParameter("t", tanggal)
                .setParameter("poli", kodePoli == null ? null : kodePoli.toUpperCase())
                .setParameter("status", status)
                .getResultList());
    }

    public Antrean ambil(String kodeBooking) {
        return db.tx(em -> cariWajib(em, kodeBooking));
    }

    public Antrean ubahStatus(String kodeBooking, Status tujuan) {
        return db.tx(em -> {
            Antrean a = cariWajib(em, kodeBooking);
            if (!a.getStatus().bisaKe(tujuan)) {
                throw ApiException.conflict("Status tidak bisa diubah dari " + a.getStatus() + " ke " + tujuan);
            }
            a.setStatus(tujuan);
            return a;
        });
    }

    /** Ringkasan per poli untuk dashboard (total, sisa kuota, jumlah per status). */
    public List<RingkasanPoli> ringkasan(LocalDate tanggal) {
        return db.tx(em -> em.createQuery("select p from Poli p order by p.kode", Poli.class)
                .getResultList().stream()
                .map(p -> {
                    List<Antrean> list = em.createQuery(
                            "select a from Antrean a where a.poli = :p and a.tanggal = :t order by a.angkaAntrean",
                            Antrean.class).setParameter("p", p).setParameter("t", tanggal).getResultList();
                    long batal = hitung(list, Status.BATAL);
                    long aktif = list.size() - batal;
                    String terakhir = list.stream()
                            .filter(a -> a.getStatus() != Status.MENUNGGU && a.getStatus() != Status.BATAL)
                            .reduce((x, y) -> y).map(Antrean::getNomorAntrean).orElse(null);
                    return new RingkasanPoli(p.getKode(), p.getNama(), p.getKuotaHarian(),
                            aktif, Math.max(p.getKuotaHarian() - aktif, 0),
                            hitung(list, Status.MENUNGGU),
                            hitung(list, Status.DIPANGGIL) + hitung(list, Status.DILAYANI),
                            hitung(list, Status.SELESAI), batal, terakhir);
                }).toList());
    }

    private static long hitung(List<Antrean> list, Status s) {
        return list.stream().filter(a -> a.getStatus() == s).count();
    }

    private static Antrean cariWajib(EntityManager em, String kodeBooking) {
        return em.createQuery("""
                select a from Antrean a join fetch a.pasien join fetch a.poli
                where a.kodeBooking = :k""", Antrean.class)
                .setParameter("k", kodeBooking)
                .getResultStream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Kode booking " + kodeBooking + " tidak ditemukan"));
    }
}
