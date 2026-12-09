package id.portofolio.simrs.service;

import id.portofolio.simrs.dto.AntreanRequest;
import id.portofolio.simrs.dto.MasterRequest.MasterPoliRequest;
import id.portofolio.simrs.entity.AuditLog.Aksi;
import id.portofolio.simrs.dto.RingkasanPoli;
import id.portofolio.simrs.entity.Antrean;
import id.portofolio.simrs.entity.Antrean.Status;
import id.portofolio.simrs.entity.JadwalDokter;
import id.portofolio.simrs.entity.Pasien;
import id.portofolio.simrs.entity.Poli;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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

    public Poli tambahPoli(MasterPoliRequest req, String aktor) {
        return db.tx(em -> {
            String kode = req.kode() == null ? "" : req.kode().trim().toUpperCase();
            if (!kode.matches("[A-Z]{3}")) throw ApiException.badRequest("Kode poli harus 3 huruf");
            if (em.find(Poli.class, kode) != null) throw ApiException.conflict("Kode poli " + kode + " sudah dipakai");
            Poli p = new Poli(kode, req.nama().trim(), req.kuotaHarian());
            em.persist(p);
            AuditService.catat(em, aktor, Aksi.CREATE, "poli", kode, "Poli baru: " + p.getNama());
            return p;
        });
    }

    public Poli ubahPoli(String kode, MasterPoliRequest req, String aktor) {
        return db.tx(em -> {
            Poli p = em.find(Poli.class, kode.trim().toUpperCase());
            if (p == null) throw ApiException.notFound("Poli " + kode + " tidak ditemukan");
            p.ubah(req.nama().trim(), req.kuotaHarian());
            AuditService.catat(em, aktor, Aksi.UPDATE, "poli", p.getKode(), "Data poli diubah");
            return p;
        });
    }

    /** Poli yang masih dirujuk jadwal, antrean, atau permintaan online tidak boleh hilang. */
    public void hapusPoli(String kode, String aktor) {
        db.tx(em -> {
            Poli p = em.find(Poli.class, kode.trim().toUpperCase());
            if (p == null) throw ApiException.notFound("Poli " + kode + " tidak ditemukan");
            List<String> pemakai = new java.util.ArrayList<>();
            Long jadwal = em.createQuery("select count(j) from JadwalDokter j where j.poli = :p", Long.class)
                    .setParameter("p", p).getSingleResult();
            if (jadwal > 0) pemakai.add(jadwal + " jadwal dokter");
            Long antrean = em.createQuery("select count(a) from Antrean a where a.poli = :p", Long.class)
                    .setParameter("p", p).getSingleResult();
            if (antrean > 0) pemakai.add(antrean + " antrean");
            Long online = em.createQuery("select count(o) from PendaftaranOnline o where o.poli = :p", Long.class)
                    .setParameter("p", p).getSingleResult();
            if (online > 0) pemakai.add(online + " permintaan daftar online");
            if (!pemakai.isEmpty()) {
                throw ApiException.conflict("Poli " + p.getKode() + " masih dipakai: " + String.join(", ", pemakai));
            }
            em.remove(p);
            AuditService.catat(em, aktor, Aksi.DELETE, "poli", p.getKode(), "Poli dihapus");
            return null;
        });
    }

    /**
     * Ambil nomor antrean. Aturan bisnis:
     * 1. Pasien & poli harus ada.
     * 2. Pasien JKN wajib punya nomor BPJS.
     * 3. Bila poli punya jadwal dokter, {@code jadwalId} wajib diisi dan sesi
     *    harus benar-benar berlangsung pada tanggal itu.
     * 4. Satu pasien hanya boleh satu antrean aktif per poli per hari.
     * 5. Tidak boleh melebihi kuota sesi dokter (dan kuota poli).
     * Baris poli dikunci (pessimistic lock) agar dua pendaftaran bersamaan
     * tidak mendapat nomor antrean yang sama.
     */
    public Antrean ambilNomor(AntreanRequest req) {
        return db.tx(em -> {
            Pasien pasien = PasienService.cariWajib(em, req.noRm());
            Poli poli = em.find(Poli.class, req.kodePoli().toUpperCase(), LockModeType.PESSIMISTIC_WRITE);
            if (poli == null) throw ApiException.notFound("Poli " + req.kodePoli() + " tidak ditemukan");

            JadwalDokter jadwal = tentukanJadwal(em, req, poli);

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

            if (jadwal != null) {
                Long diSesi = em.createQuery("""
                        select count(a) from Antrean a
                        where a.jadwal = :j and a.tanggal = :t and a.status <> :batal""", Long.class)
                        .setParameter("j", jadwal).setParameter("t", req.tanggal())
                        .setParameter("batal", Status.BATAL).getSingleResult();
                if (diSesi >= jadwal.getKuota()) {
                    throw ApiException.conflict("Kuota sesi " + jadwal.getDokter().getNama()
                            + " (" + jadwal.getJam() + ") sudah penuh");
                }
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
            a.setJadwal(jadwal);
            a.setTanggal(req.tanggal());
            a.setJenisPasien(req.jenisPasien());
            a.setAngkaAntrean(angka);
            a.setNomorAntrean(String.format("%s-%03d", poli.getKode(), angka));
            a.setKodeBooking(req.tanggal().format(KODE_TGL) + poli.getKode() + String.format("%03d", angka));
            em.persist(a);
            return a;
        });
    }

    /** Sesi dokter untuk pendaftaran ini; null hanya bila poli memang belum punya jadwal. */
    private JadwalDokter tentukanJadwal(EntityManager em, AntreanRequest req, Poli poli) {
        Long jumlahJadwal = em.createQuery(
                "select count(j) from JadwalDokter j where j.poli = :p", Long.class)
                .setParameter("p", poli).getSingleResult();
        if (jumlahJadwal == 0) return null;

        if (req.jadwalId() == null) {
            throw ApiException.badRequest("Poli " + poli.getNama()
                    + " memiliki jadwal dokter; sertakan jadwalId sesuai sesi yang dipilih");
        }
        JadwalDokter jadwal = em.find(JadwalDokter.class, req.jadwalId(), LockModeType.PESSIMISTIC_WRITE);
        if (jadwal == null) {
            throw ApiException.badRequest("Jadwal dokter dengan id " + req.jadwalId() + " tidak ditemukan");
        }
        if (!jadwal.getPoli().getKode().equals(poli.getKode())) {
            throw ApiException.badRequest("Jadwal yang dipilih bukan untuk " + poli.getNama());
        }
        if (!jadwal.berlakuPada(req.tanggal())) {
            throw ApiException.badRequest("Dokter " + jadwal.getDokter().getNama()
                    + " tidak praktik pada " + req.tanggal() + " (jadwal hari " + jadwal.getHari() + ")");
        }
        return jadwal;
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

    /**
     * Ubah status antrean. Baris antrean dikunci (pessimistic lock) selama
     * baca-cek-tulis, supaya dua permintaan bersamaan tidak sama-sama membaca
     * status lama lalu saling menimpa (mis. satu "Panggil" dan satu "Batal"
     * keduanya sukses, salah satu transisi hilang).
     */
    public Antrean ubahStatus(String kodeBooking, Status tujuan) {
        return db.tx(em -> {
            Long id = em.createQuery("select a.id from Antrean a where a.kodeBooking = :k", Long.class)
                    .setParameter("k", kodeBooking)
                    .getResultStream().findFirst()
                    .orElseThrow(() -> ApiException.notFound("Kode booking " + kodeBooking + " tidak ditemukan"));
            Antrean a = em.find(Antrean.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (!a.getStatus().bisaKe(tujuan)) {
                throw ApiException.conflict("Status tidak bisa diubah dari " + a.getStatus() + " ke " + tujuan);
            }
            a.setStatus(tujuan);
            // Mulai dilayani = buka kunjungan klinis untuk catatan dokter.
            if (tujuan == Status.DILAYANI) {
                KunjunganService.bukaBilaBelum(em, a);
            }
            return a;
        });
    }

    /**
     * Ringkasan per poli untuk dashboard (total, sisa kuota, jumlah per status).
     * Semua antrean tanggal itu diambil dalam SATU query lalu dihitung di memori,
     * supaya jumlah query tidak bertambah setiap ada poli baru (N+1).
     */
    public List<RingkasanPoli> ringkasan(LocalDate tanggal) {
        return db.tx(em -> {
            List<Poli> poli = em.createQuery("select p from Poli p order by p.kode", Poli.class)
                    .getResultList();
            Map<String, List<Antrean>> perPoli = em.createQuery(
                            "select a from Antrean a join fetch a.poli where a.tanggal = :t order by a.angkaAntrean",
                            Antrean.class)
                    .setParameter("t", tanggal)
                    .getResultList().stream()
                    .collect(Collectors.groupingBy(a -> a.getPoli().getKode()));

            return poli.stream().map(p -> {
                List<Antrean> list = perPoli.getOrDefault(p.getKode(), List.of());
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
            }).toList();
        });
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
