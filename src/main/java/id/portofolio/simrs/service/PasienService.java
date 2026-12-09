package id.portofolio.simrs.service;

import id.portofolio.simrs.dto.PasienRequest;
import id.portofolio.simrs.entity.Pasien;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;

public class PasienService {

    private final Database db;

    @Inject
    public PasienService(Database db) {
        this.db = db;
    }

    public Pasien tambah(PasienRequest req) {
        return db.tx(em -> tambahDalamTransaksi(em, req));
    }

    /** Sama dengan {@link #tambah} tetapi memakai transaksi pemanggil (agar atomik). */
    public Pasien tambahDalamTransaksi(EntityManager em, PasienRequest req) {
        cekDuplikat(em, req, null);
        Pasien p = new Pasien();
        isi(p, req);
        em.persist(p);
        em.flush(); // agar id terisi untuk membentuk nomor RM
        p.setNoRm(String.format("RM-%06d", p.getId()));
        return p;
    }

    public static Optional<Pasien> cariBerdasarkanNik(EntityManager em, String nik) {
        return em.createQuery("select p from Pasien p where p.nik = :n", Pasien.class)
                .setParameter("n", nik).getResultStream().findFirst();
    }

    public static Optional<Pasien> cariBerdasarkanBpjs(EntityManager em, String bpjs) {
        if (bpjs == null || bpjs.isBlank()) return Optional.empty();
        return em.createQuery("select p from Pasien p where p.noBpjs = :b", Pasien.class)
                .setParameter("b", bpjs).getResultStream().findFirst();
    }

    public Pasien ubah(String noRm, PasienRequest req) {
        return db.tx(em -> {
            Pasien p = cariWajib(em, noRm);
            cekDuplikat(em, req, p.getId());
            isi(p, req);
            return p;
        });
    }

    public void hapus(String noRm) {
        db.tx(em -> {
            Pasien p = cariWajib(em, noRm);
            Long jumlahAntrean = em.createQuery(
                    "select count(a) from Antrean a where a.pasien = :p", Long.class)
                    .setParameter("p", p).getSingleResult();
            if (jumlahAntrean > 0) {
                throw ApiException.conflict("Pasien sudah memiliki riwayat antrean, tidak bisa dihapus");
            }
            em.remove(p);
            return null;
        });
    }

    public Pasien ambil(String noRm) {
        return db.tx(em -> cariWajib(em, noRm));
    }

    /** Cari berdasarkan nama (sebagian), NIK, atau nomor BPJS. */
    public List<Pasien> cari(String kataKunci, int halaman, int ukuran) {
        return db.tx(em -> {
            String q = kataKunci == null ? "" : kataKunci.trim().toLowerCase();
            return em.createQuery("""
                    select p from Pasien p
                    where :q = '' or lower(p.nama) like :like or p.nik = :q or p.noBpjs = :q
                    order by p.id""", Pasien.class)
                    .setParameter("q", q)
                    .setParameter("like", "%" + q + "%")
                    .setFirstResult(Math.max(halaman - 1, 0) * ukuran)
                    .setMaxResults(ukuran)
                    .getResultList();
        });
    }

    static Pasien cariWajib(EntityManager em, String noRm) {
        return em.createQuery("select p from Pasien p where p.noRm = :rm", Pasien.class)
                .setParameter("rm", noRm)
                .getResultStream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Pasien dengan no RM " + noRm + " tidak ditemukan"));
    }

    private void cekDuplikat(EntityManager em, PasienRequest req, Long kecualiId) {
        Optional<Pasien> nik = em.createQuery("select p from Pasien p where p.nik = :nik", Pasien.class)
                .setParameter("nik", req.nik()).getResultStream().findFirst();
        if (nik.isPresent() && !nik.get().getId().equals(kecualiId)) {
            throw ApiException.conflict("NIK sudah terdaftar dengan no RM " + nik.get().getNoRm());
        }
        if (req.noBpjs() != null && !req.noBpjs().isBlank()) {
            Optional<Pasien> bpjs = em.createQuery("select p from Pasien p where p.noBpjs = :b", Pasien.class)
                    .setParameter("b", req.noBpjs()).getResultStream().findFirst();
            if (bpjs.isPresent() && !bpjs.get().getId().equals(kecualiId)) {
                throw ApiException.conflict("Nomor BPJS sudah terdaftar dengan no RM " + bpjs.get().getNoRm());
            }
        }
    }

    private void isi(Pasien p, PasienRequest req) {
        p.setNik(req.nik());
        p.setNoBpjs(req.noBpjs() == null || req.noBpjs().isBlank() ? null : req.noBpjs());
        p.setNama(req.nama().trim());
        p.setJenisKelamin(req.jenisKelamin());
        p.setTanggalLahir(req.tanggalLahir());
        p.setAlamat(req.alamat());
        p.setNoHp(req.noHp());
    }
}
