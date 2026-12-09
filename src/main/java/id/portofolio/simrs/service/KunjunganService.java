package id.portofolio.simrs.service;

import id.portofolio.simrs.dto.ResepRequest;
import id.portofolio.simrs.dto.TutupKunjunganRequest;
import id.portofolio.simrs.entity.Antrean;
import id.portofolio.simrs.entity.Antrean.Status;
import id.portofolio.simrs.entity.Kunjungan;
import id.portofolio.simrs.entity.Resep;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;

/**
 * Kunjungan klinis. Siklusnya mengikuti antrean:
 * DILAYANI membuka kunjungan, menutup kunjungan menyelesaikan antrean.
 */
public class KunjunganService {

    private final Database db;

    @Inject
    public KunjunganService(Database db) {
        this.db = db;
    }

    /**
     * Buka kunjungan saat antrean mulai dilayani. Dipanggil dari
     * {@link AntreanService#ubahStatus}. Idempoten: bila sudah ada, dikembalikan.
     */
    static Kunjungan bukaBilaBelum(EntityManager em, Antrean antrean) {
        Kunjungan ada = em.createQuery(
                        "select k from Kunjungan k where k.antrean = :a", Kunjungan.class)
                .setParameter("a", antrean)
                .getResultStream().findFirst().orElse(null);
        if (ada != null) return ada;

        Kunjungan k = new Kunjungan(antrean);
        // Snapshot penjamin: dari permintaan online bila ada, selain itu diturunkan dari jenis pasien.
        var online = PendaftaranOnlineService.cariUntukAntrean(em, antrean);
        if (online.isPresent()) {
            k.setPenjamin(online.get().getPenjamin());
            k.setNomorPolis(online.get().getNomorPolis());
        } else {
            k.setPenjamin("JKN".equals(antrean.getJenisPasien())
                    ? id.portofolio.simrs.entity.PendaftaranOnline.Penjamin.BPJS
                    : id.portofolio.simrs.entity.PendaftaranOnline.Penjamin.TUNAI);
        }
        em.persist(k);
        return k;
    }

    public Kunjungan cariUntukAntrean(String kodeBooking) {
        return db.tx(em -> {
            Kunjungan k = em.createQuery("""
                    select distinct k from Kunjungan k
                    left join fetch k.resep
                    join fetch k.antrean a join fetch a.pasien join fetch a.poli
                    where a.kodeBooking = :k""", Kunjungan.class)
                    .setParameter("k", kodeBooking)
                    .getResultStream().findFirst().orElse(null);
            if (k == null) {
                throw ApiException.notFound("Antrean " + kodeBooking + " belum memiliki kunjungan");
            }
            return k;
        });
    }

    /**
     * Tambah satu baris obat selama kunjungan berlangsung. Resep yang sudah
     * masuk rekam medis tidak boleh diubah setelah kunjungan ditutup.
     */
    public Resep tambahResep(String kodeBooking, ResepRequest req) {
        return db.tx(em -> {
            Kunjungan k = cariKunjungan(em, kodeBooking);
            if (!k.masihBerlangsung()) {
                throw ApiException.conflict(
                        "Kunjungan sudah " + k.getStatus() + "; resep tidak bisa diubah lagi");
            }
            Resep r = new Resep(k, req.obat(), req.dosis(), req.jumlah(), req.aturanPakai());
            em.persist(r);
            return r;
        });
    }

    /** Resep untuk satu antrean; kosong bila kunjungan ada tetapi belum ada obat. */
    public List<Resep> daftarResep(String kodeBooking) {
        return db.tx(em -> {
            Kunjungan k = cariKunjungan(em, kodeBooking);
            return em.createQuery(
                            "select r from Resep r where r.kunjungan = :k order by r.dibuatPada, r.id",
                            Resep.class)
                    .setParameter("k", k)
                    .getResultList();
        });
    }

    private static Antrean cariAntrean(EntityManager em, String kodeBooking) {
        return em.createQuery("""
                select a from Antrean a
                join fetch a.pasien join fetch a.poli
                where a.kodeBooking = :k""", Antrean.class)
                .setParameter("k", kodeBooking)
                .getResultStream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Kode booking " + kodeBooking + " tidak ditemukan"));
    }

    /** Cari kunjungan untuk satu kode booking; 404 bila belum ada. */
    static Kunjungan cariKunjungan(EntityManager em, String kodeBooking) {
        Kunjungan k = em.createQuery("""
                select k from Kunjungan k
                join fetch k.antrean a
                where a.kodeBooking = :k""", Kunjungan.class)
                .setParameter("k", kodeBooking)
                .getResultStream().findFirst().orElse(null);
        if (k == null) {
            throw ApiException.notFound("Antrean " + kodeBooking + " belum memiliki kunjungan");
        }
        return k;
    }

    /**
     * Tutup kunjungan dan selesaikan antreannya dalam satu transaksi.
     * Kunjungan yang sudah selesai tidak bisa diubah (rekam medis bukan draf).
     */
    public Kunjungan tutup(String kodeBooking, TutupKunjunganRequest req) {
        return db.tx(em -> {
            Antrean a = cariAntrean(em, kodeBooking);
            Kunjungan k = em.createQuery("""
                            select distinct k from Kunjungan k
                            left join fetch k.resep
                            where k.antrean = :a""", Kunjungan.class)
                    .setParameter("a", a)
                    .getResultStream().findFirst().orElse(null);
            if (k == null) {
                throw ApiException.conflict("Kunjungan baru bisa ditutup setelah pasien DILAYANI");
            }
            if (k.getStatus() == Kunjungan.Status.SELESAI) {
                throw ApiException.conflict("Kunjungan sudah selesai dan tidak bisa diubah");
            }
            if (a.getStatus() != Status.DILAYANI) {
                throw ApiException.conflict("Antrean berstatus " + a.getStatus()
                        + "; kunjungan hanya bisa ditutup saat DILAYANI");
            }

            k.selesaikan(req.keluhan(), req.diagnosis(), req.catatan());
            a.setStatus(Status.SELESAI);
            return k;
        });
    }

    /** Riwayat kunjungan seorang pasien, terbaru lebih dulu, lengkap dengan resepnya. */
    public List<Kunjungan> riwayat(String noRm) {
        return db.tx(em -> em.createQuery("""
                select distinct k from Kunjungan k
                left join fetch k.resep
                join fetch k.antrean a join fetch a.pasien join fetch a.poli
                where a.pasien.noRm = :rm
                order by k.mulai desc""", Kunjungan.class)
                .setParameter("rm", noRm)
                .getResultList());
    }
}
