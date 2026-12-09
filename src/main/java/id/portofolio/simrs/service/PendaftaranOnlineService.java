package id.portofolio.simrs.service;

import id.portofolio.simrs.dto.AntreanRequest;
import id.portofolio.simrs.dto.OpsiJadwal;
import id.portofolio.simrs.dto.PasienRequest;
import id.portofolio.simrs.dto.PendaftaranOnlineRequest;
import id.portofolio.simrs.dto.PendaftaranPublikView;
import id.portofolio.simrs.entity.AuditLog.Aksi;
import id.portofolio.simrs.entity.Antrean;
import id.portofolio.simrs.entity.JadwalDokter;
import id.portofolio.simrs.entity.Pasien;
import id.portofolio.simrs.entity.PendaftaranOnline;
import id.portofolio.simrs.entity.PendaftaranOnline.Penjamin;
import id.portofolio.simrs.entity.PendaftaranOnline.Status;
import id.portofolio.simrs.entity.Poli;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Pendaftaran online: pasien mengajukan, petugas mengonfirmasi (membuat antrean lewat
 * {@link AntreanService#ambilNomor(EntityManager, AntreanRequest)} dalam satu transaksi,
 * sehingga kuota dan lock tetap satu pintu) atau menolak.
 */
public class PendaftaranOnlineService {

    private static final int BATAS_HARI = 7;
    private static final DateTimeFormatter KODE_TGL = DateTimeFormatter.ofPattern("yyMMdd");

    private final Database db;
    private final AntreanService antreanService;
    private final PasienService pasienService;
    private final JadwalService jadwalService;

    @Inject
    public PendaftaranOnlineService(Database db, AntreanService antreanService,
                                    PasienService pasienService, JadwalService jadwalService) {
        this.db = db;
        this.antreanService = antreanService;
        this.pasienService = pasienService;
        this.jadwalService = jadwalService;
    }

    /** Hasil konfirmasi; {@code baru} false bila permintaan sudah dikonfirmasi sebelumnya (replay). */
    public record Konfirmasi(Antrean antrean, boolean baru) { }

    // ---- Ajukan & cek -------------------------------------------------------

    public PendaftaranOnline ajukan(PendaftaranOnlineRequest req) {
        return db.tx(em -> {
            LocalDate hariIni = LocalDate.now();
            if (req.tanggal().isBefore(hariIni) || req.tanggal().isAfter(hariIni.plusDays(BATAS_HARI))) {
                throw ApiException.badRequest("Tanggal kunjungan harus dalam " + BATAS_HARI
                        + " hari ke depan (mulai hari ini)");
            }
            Poli poli = em.find(Poli.class, req.kodePoli().trim().toUpperCase());
            if (poli == null) throw ApiException.badRequest("Poli " + req.kodePoli() + " tidak ditemukan");

            JadwalDokter jadwal = null;
            if (req.jadwalId() != null) {
                jadwal = em.find(JadwalDokter.class, req.jadwalId());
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
            } else {
                Long punyaJadwal = em.createQuery(
                        "select count(j) from JadwalDokter j where j.poli = :p", Long.class)
                        .setParameter("p", poli).getSingleResult();
                if (punyaJadwal > 0) {
                    throw ApiException.badRequest("Poli " + poli.getNama()
                            + " memiliki jadwal dokter; pilih sesi dokter (jadwalId)");
                }
            }

            if (req.penjamin() == Penjamin.BPJS && blank(req.noBpjs())) {
                throw ApiException.badRequest("Penjamin BPJS wajib menyertakan nomor BPJS");
            }
            if (req.penjamin() == Penjamin.ASURANSI && blank(req.nomorPolis())) {
                throw ApiException.badRequest("Penjamin ASURANSI wajib menyertakan nomor polis");
            }

            Long tertunda = em.createQuery("""
                    select count(p) from PendaftaranOnline p
                    where p.nik = :nik and p.poli = :poli and p.tanggal = :t and p.status = :s""", Long.class)
                    .setParameter("nik", req.nik()).setParameter("poli", poli)
                    .setParameter("t", req.tanggal()).setParameter("s", Status.MENUNGGU_KONFIRMASI)
                    .getSingleResult();
            if (tertunda > 0) throw sudahAdaPermintaan();

            PendaftaranOnline p = new PendaftaranOnline(req.nama().trim(), req.nik(),
                    blank(req.noBpjs()) ? null : req.noBpjs(), req.noHp(),
                    req.jenisKelamin(), req.tanggalLahir(), req.tanggal(), req.keluhan().trim(),
                    req.penjamin(), blank(req.nomorPolis()) ? null : req.nomorPolis().trim());
            p.setKode(kodeBaru(em));
            p.setPoli(poli);
            p.setJadwal(jadwal);
            em.persist(p);
            try {
                em.flush(); // unique index (nik, poli, tanggal, slot_pending) menangkap balapan dua pengajuan
            } catch (PersistenceException e) {
                if (pelanggaranIntegritas(e)) throw sudahAdaPermintaan();
                throw e;
            }
            AuditService.catat(em, "publik", Aksi.CREATE, "pendaftaran_online", p.getKode(),
                    "Permintaan daftar online");
            return p;
        });
    }

    public PendaftaranPublikView lihatPublik(String kode) {
        return db.tx(em -> PendaftaranPublikView.dari(cariWajib(em, kode, null)));
    }

    public List<PendaftaranOnline> daftar(Status status, LocalDate tanggal) {
        return db.tx(em -> em.createQuery("""
                select p from PendaftaranOnline p join fetch p.poli
                where (:status is null or p.status = :status)
                  and (:tanggal is null or p.tanggal = :tanggal)
                order by p.dibuatPada, p.id""", PendaftaranOnline.class)
                .setParameter("status", status).setParameter("tanggal", tanggal).getResultList());
    }

    /** Sesi tujuh hari ke depan (hari ini sampai +6) + poli tanpa jadwal, tanpa data internal dokter. */
    public List<OpsiJadwal> opsi() {
        List<OpsiJadwal> hasil = new ArrayList<>();
        List<Poli> semuaPoli = antreanService.semuaPoli();
        LocalDate hariIni = LocalDate.now();
        List<String> poliBerjadwal = jadwalService.daftar(null).stream()
                .map(j -> j.getPoli().getKode()).distinct().toList();
        for (int i = 0; i < BATAS_HARI; i++) {
            LocalDate tgl = hariIni.plusDays(i);
            for (JadwalDokter j : jadwalService.daftar(tgl)) {
                hasil.add(new OpsiJadwal(j.getPoli().getKode(), j.getPoli().getNama(),
                        j.getDokter().getKodeDokter(), j.getDokter().getNama(), j.getId(),
                        tgl.toString(), j.getHari(), j.getJam(), j.getKuota()));
            }
            for (Poli p : semuaPoli) {
                if (!poliBerjadwal.contains(p.getKode())) {
                    hasil.add(new OpsiJadwal(p.getKode(), p.getNama(), null, null, null,
                            tgl.toString(), null, null, p.getKuotaHarian()));
                }
            }
        }
        return hasil;
    }

    // ---- Konfirmasi & tolak -----------------------------------------------

    public Konfirmasi konfirmasi(String kode, String noRm, String aktor) {
        return db.tx(em -> {
            PendaftaranOnline p = cariWajib(em, kode, LockModeType.PESSIMISTIC_WRITE);
            if (p.getStatus() == Status.DITOLAK) {
                throw ApiException.conflict("Permintaan " + kode + " sudah ditolak");
            }
            if (p.getStatus() == Status.DIKONFIRMASI) return new Konfirmasi(p.getAntrean(), false);
            if (p.getTanggal().isBefore(LocalDate.now())) {
                throw ApiException.conflict("Tanggal kunjungan sudah lewat; permintaan tidak bisa dikonfirmasi");
            }

            Pasien pasien = pilihPasien(em, p, noRm);
            if (p.getPenjamin() == Penjamin.BPJS && pasien.getNoBpjs() == null) {
                throw ApiException.conflict("Penjamin BPJS: lengkapi nomor BPJS pasien "
                        + pasien.getNoRm() + " terlebih dahulu");
            }
            String jenis = p.getPenjamin() == Penjamin.BPJS ? "JKN" : "UMUM";
            Antrean a = antreanService.ambilNomor(em, new AntreanRequest(pasien.getNoRm(),
                    p.getPoli().getKode(), p.getTanggal(), jenis,
                    p.getJadwal() == null ? null : p.getJadwal().getId()));
            p.konfirmasi(a, aktor);
            AuditService.catat(em, aktor, Aksi.UPDATE, "pendaftaran_online", p.getKode(),
                    "Dikonfirmasi menjadi antrean " + a.getKodeBooking());
            return new Konfirmasi(a, true);
        });
    }

    public PendaftaranOnline tolak(String kode, String alasan, String aktor) {
        return db.tx(em -> {
            PendaftaranOnline p = cariWajib(em, kode, LockModeType.PESSIMISTIC_WRITE);
            if (p.getStatus() != Status.MENUNGGU_KONFIRMASI) {
                throw ApiException.conflict("Permintaan " + kode + " sudah " + p.getStatus().name().toLowerCase()
                        + "; tidak bisa ditolak");
            }
            p.tolak(alasan.trim(), aktor);
            AuditService.catat(em, aktor, Aksi.UPDATE, "pendaftaran_online", p.getKode(), "Ditolak");
            return p;
        });
    }

    /** Permintaan yang menjadi sumber sebuah antrean (null bila antrean dibuat langsung oleh petugas). */
    static Optional<PendaftaranOnline> cariUntukAntrean(EntityManager em, Antrean antrean) {
        return em.createQuery("select p from PendaftaranOnline p where p.antrean = :a", PendaftaranOnline.class)
                .setParameter("a", antrean).getResultStream().findFirst();
    }

    // ---- Internal ------------------------------------------------------------

    /**
     * Memilih pasien yang tepat tanpa pernah menempelkan data ke orang yang salah:
     * noRm eksplisit harus cocok NIK-nya; tanpa noRm dicocokkan lewat NIK; nomor BPJS
     * yang dimiliki orang lain menghasilkan 409 (lewat cek duplikat saat membuat pasien baru).
     */
    private Pasien pilihPasien(EntityManager em, PendaftaranOnline p, String noRm) {
        Pasien pasien;
        if (!blank(noRm)) {
            pasien = PasienService.cariWajib(em, noRm.trim());
            if (!pasien.getNik().equals(p.getNik())) {
                throw ApiException.conflict("NIK pasien " + pasien.getNoRm()
                        + " tidak sama dengan NIK pada permintaan");
            }
        } else {
            Optional<Pasien> perNik = PasienService.cariBerdasarkanNik(em, p.getNik());
            Optional<Pasien> perBpjs = PasienService.cariBerdasarkanBpjs(em, p.getNoBpjs());
            if (perNik.isPresent() && perBpjs.isPresent()
                    && !perNik.get().getId().equals(perBpjs.get().getId())) {
                throw ApiException.conflict("NIK dan nomor BPJS pada permintaan milik dua pasien berbeda ("
                        + perNik.get().getNoRm() + " dan " + perBpjs.get().getNoRm() + ")");
            }
            pasien = perNik.orElseGet(() -> pasienService.tambahDalamTransaksi(em, new PasienRequest(
                    p.getNik(), p.getNoBpjs(), p.getNama(), p.getJenisKelamin(),
                    p.getTanggalLahir(), null, p.getNoHp())));
        }
        if (p.getNoBpjs() != null && pasien.getNoBpjs() != null && !pasien.getNoBpjs().equals(p.getNoBpjs())) {
            throw ApiException.conflict("Nomor BPJS pada permintaan berbeda dengan data pasien "
                    + pasien.getNoRm());
        }
        return pasien;
    }

    private static PendaftaranOnline cariWajib(EntityManager em, String kode, LockModeType kunci) {
        var q = em.createQuery("select p from PendaftaranOnline p where p.kode = :k", PendaftaranOnline.class)
                .setParameter("k", kode == null ? "" : kode.trim().toUpperCase());
        if (kunci != null) q.setLockMode(kunci);
        return q.getResultStream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Permintaan daftar online " + kode + " tidak ditemukan"));
    }

    private static String kodeBaru(EntityManager em) {
        for (int i = 0; i < 5; i++) {
            String kode = "ONL-" + LocalDate.now().format(KODE_TGL) + "-"
                    + UUID.randomUUID().toString().replace("-", "").substring(0, 4).toUpperCase();
            Long ada = em.createQuery("select count(p) from PendaftaranOnline p where p.kode = :k", Long.class)
                    .setParameter("k", kode).getSingleResult();
            if (ada == 0) return kode;
        }
        throw new IllegalStateException("Gagal membuat kode pendaftaran unik");
    }

    private static ApiException sudahAdaPermintaan() {
        return ApiException.conflict("Sudah ada permintaan daftar online yang menunggu konfirmasi "
                + "untuk NIK, poli, dan tanggal yang sama");
    }

    private static boolean pelanggaranIntegritas(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && sql.getSQLState() != null && sql.getSQLState().startsWith("23")) {
                return true;
            }
            if (t.getCause() == t) break;
        }
        return false;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
