package id.portofolio.simrs.service;

import id.portofolio.simrs.entity.Dokter;
import id.portofolio.simrs.entity.JadwalDokter;
import jakarta.inject.Inject;
import java.time.LocalDate;
import java.util.List;

/** Data dokter dan jadwal praktik. */
public class JadwalService {

    private final Database db;

    @Inject
    public JadwalService(Database db) {
        this.db = db;
    }

    public List<Dokter> semuaDokter() {
        return db.tx(em -> em.createQuery(
                "select d from Dokter d where d.aktif = true order by d.nama", Dokter.class)
                .getResultList());
    }

    /** Semua sesi bila {@code tanggal} null; sesi yang berlaku pada tanggal itu bila diisi. */
    public List<JadwalDokter> daftar(LocalDate tanggal) {
        return db.tx(em -> {
            List<JadwalDokter> semua = em.createQuery("""
                    select j from JadwalDokter j
                    join fetch j.dokter join fetch j.poli
                    where j.dokter.aktif = true
                    order by j.hari, j.jamMulai""", JadwalDokter.class).getResultList();
            if (tanggal == null) return semua;
            return semua.stream().filter(j -> j.berlakuPada(tanggal)).toList();
        });
    }

    public JadwalDokter cariWajib(jakarta.persistence.EntityManager em, Long id) {
        JadwalDokter j = em.find(JadwalDokter.class, id);
        if (j == null) throw ApiException.badRequest("Jadwal dokter dengan id " + id + " tidak ditemukan");
        return j;
    }

    static void isiAwal(Database db) {
        db.tx(em -> {
            Long ada = em.createQuery("select count(d) from Dokter d", Long.class).getSingleResult();
            if (ada > 0) return null;

            Dokter budi = new Dokter("D001", "dr. Budi Santoso, Sp.PD", "Penyakit Dalam", "SIP-001");
            Dokter rina = new Dokter("D002", "dr. Rina Wulandari, Sp.A", "Anak", "SIP-002");
            Dokter agus = new Dokter("D003", "drg. Agus Wijaya", "Gigi", "SIP-003");
            em.persist(budi);
            em.persist(rina);
            em.persist(agus);

            var poli = new java.util.HashMap<String, id.portofolio.simrs.entity.Poli>();
            em.createQuery("select p from id.portofolio.simrs.entity.Poli p",
                    id.portofolio.simrs.entity.Poli.class).getResultList()
                    .forEach(p -> poli.put(p.getKode(), p));

            var senin = java.time.DayOfWeek.MONDAY;
            var rabu = java.time.DayOfWeek.WEDNESDAY;
            var jumat = java.time.DayOfWeek.FRIDAY;
            // Pagi
            em.persist(new JadwalDokter(budi, poli.get("INT"), senin,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), 15));
            em.persist(new JadwalDokter(rina, poli.get("ANA"), senin,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(11, 0), 12));
            // Siang — kuota kecil supaya mudah diuji batasnya
            em.persist(new JadwalDokter(rina, poli.get("ANA"), senin,
                    java.time.LocalTime.of(13, 0), java.time.LocalTime.of(15, 0), 2));
            em.persist(new JadwalDokter(agus, poli.get("GIG"), rabu,
                    java.time.LocalTime.of(9, 0), java.time.LocalTime.of(12, 0), 10));
            em.persist(new JadwalDokter(budi, poli.get("INT"), jumat,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(11, 0), 10));
            // Poli tambahan mengikuti struktur situs RS; nama dokter fiktif.
            Dokter dD004 = new Dokter("D004", "dr. Sari Lestari, Sp.OG (K)", "Kebidanan dan Anak", "SIP-004");
            em.persist(dD004);
            Dokter dD005 = new Dokter("D005", "dr. Hendra Pratama, Sp.OT", "Ortopedi", "SIP-005");
            em.persist(dD005);
            Dokter dD006 = new Dokter("D006", "Bd. Lina Maharani, S.Tr.Keb", "Laktasi", "SIP-006");
            em.persist(dD006);
            Dokter dD007 = new Dokter("D007", "dr. Wawan Setiadi, Sp.P", "Paru", "SIP-007");
            em.persist(dD007);
            Dokter dD008 = new Dokter("D008", "dr. Dimas Anggoro, Sp.B", "Bedah", "SIP-008");
            em.persist(dD008);
            Dokter dD009 = new Dokter("D009", "dr. Fitri Handayani", "Vaksinasi", "SIP-009");
            em.persist(dD009);
            Dokter dD010 = new Dokter("D010", "drg. Bayu Nugroho, Sp.BM", "Bedah Mulut", "SIP-010");
            em.persist(dD010);
            Dokter dD011 = new Dokter("D011", "drg. Citra Ayu, Sp.KG", "Konservasi Gigi", "SIP-011");
            em.persist(dD011);
            Dokter dD012 = new Dokter("D012", "dr. Yusuf Hakim, Sp.JP", "Jantung", "SIP-012");
            em.persist(dD012);
            Dokter dD013 = new Dokter("D013", "dr. Nadia Rahmi, Sp.M", "Mata", "SIP-013");
            em.persist(dD013);
            Dokter dD014 = new Dokter("D014", "Dian Kusuma, M.Psi., Psikolog", "Psikologi Klinis", "SIP-014");
            em.persist(dD014);
            Dokter dD015 = new Dokter("D015", "dr. Taufik Ramadhan, Sp.N", "Saraf", "SIP-015");
            em.persist(dD015);
            Dokter dD016 = new Dokter("D016", "dr. Mega Oktavia, Sp.THT-KL", "THT", "SIP-016");
            em.persist(dD016);
            em.persist(new JadwalDokter(dD004, poli.get("KIA"), java.time.DayOfWeek.TUESDAY,
                    java.time.LocalTime.of(7, 0), java.time.LocalTime.of(12, 0), 30));
            em.persist(new JadwalDokter(dD004, poli.get("KIA"), java.time.DayOfWeek.THURSDAY,
                    java.time.LocalTime.of(13, 0), java.time.LocalTime.of(16, 0), 20));
            em.persist(new JadwalDokter(dD005, poli.get("ORT"), java.time.DayOfWeek.WEDNESDAY,
                    java.time.LocalTime.of(13, 0), java.time.LocalTime.of(17, 0), 25));
            em.persist(new JadwalDokter(dD005, poli.get("ORT"), java.time.DayOfWeek.SATURDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(11, 0), 15));
            em.persist(new JadwalDokter(dD006, poli.get("LAK"), java.time.DayOfWeek.TUESDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(11, 0), 20));
            em.persist(new JadwalDokter(dD006, poli.get("LAK"), java.time.DayOfWeek.FRIDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(11, 0), 20));
            em.persist(new JadwalDokter(dD007, poli.get("PAR"), java.time.DayOfWeek.TUESDAY,
                    java.time.LocalTime.of(15, 0), java.time.LocalTime.of(17, 0), 25));
            em.persist(new JadwalDokter(dD007, poli.get("PAR"), java.time.DayOfWeek.THURSDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), 20));
            em.persist(new JadwalDokter(dD008, poli.get("BED"), java.time.DayOfWeek.WEDNESDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), 25));
            em.persist(new JadwalDokter(dD008, poli.get("BED"), java.time.DayOfWeek.FRIDAY,
                    java.time.LocalTime.of(13, 0), java.time.LocalTime.of(16, 0), 15));
            em.persist(new JadwalDokter(dD009, poli.get("VAK"), java.time.DayOfWeek.MONDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(11, 0), 40));
            em.persist(new JadwalDokter(dD009, poli.get("VAK"), java.time.DayOfWeek.SATURDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), 40));
            em.persist(new JadwalDokter(dD010, poli.get("BMI"), java.time.DayOfWeek.THURSDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), 20));
            em.persist(new JadwalDokter(dD010, poli.get("BMI"), java.time.DayOfWeek.SATURDAY,
                    java.time.LocalTime.of(13, 0), java.time.LocalTime.of(15, 0), 10));
            em.persist(new JadwalDokter(dD011, poli.get("KGJ"), java.time.DayOfWeek.TUESDAY,
                    java.time.LocalTime.of(9, 0), java.time.LocalTime.of(12, 0), 20));
            em.persist(new JadwalDokter(dD011, poli.get("KGJ"), java.time.DayOfWeek.FRIDAY,
                    java.time.LocalTime.of(13, 0), java.time.LocalTime.of(16, 0), 15));
            em.persist(new JadwalDokter(dD012, poli.get("JAN"), java.time.DayOfWeek.TUESDAY,
                    java.time.LocalTime.of(18, 0), java.time.LocalTime.of(21, 0), 25));
            em.persist(new JadwalDokter(dD012, poli.get("JAN"), java.time.DayOfWeek.THURSDAY,
                    java.time.LocalTime.of(18, 0), java.time.LocalTime.of(21, 0), 25));
            em.persist(new JadwalDokter(dD013, poli.get("MTA"), java.time.DayOfWeek.WEDNESDAY,
                    java.time.LocalTime.of(15, 0), java.time.LocalTime.of(18, 0), 25));
            em.persist(new JadwalDokter(dD013, poli.get("MTA"), java.time.DayOfWeek.SATURDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), 20));
            em.persist(new JadwalDokter(dD014, poli.get("PSI"), java.time.DayOfWeek.THURSDAY,
                    java.time.LocalTime.of(13, 0), java.time.LocalTime.of(16, 0), 20));
            em.persist(new JadwalDokter(dD014, poli.get("PSI"), java.time.DayOfWeek.SUNDAY,
                    java.time.LocalTime.of(9, 0), java.time.LocalTime.of(12, 0), 10));
            em.persist(new JadwalDokter(dD015, poli.get("SAR"), java.time.DayOfWeek.TUESDAY,
                    java.time.LocalTime.of(13, 0), java.time.LocalTime.of(17, 0), 25));
            em.persist(new JadwalDokter(dD015, poli.get("SAR"), java.time.DayOfWeek.FRIDAY,
                    java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), 25));
            em.persist(new JadwalDokter(dD016, poli.get("THT"), java.time.DayOfWeek.WEDNESDAY,
                    java.time.LocalTime.of(18, 0), java.time.LocalTime.of(21, 0), 25));
            em.persist(new JadwalDokter(dD016, poli.get("THT"), java.time.DayOfWeek.SATURDAY,
                    java.time.LocalTime.of(13, 0), java.time.LocalTime.of(16, 0), 20));
            return null;
        });
    }
}
