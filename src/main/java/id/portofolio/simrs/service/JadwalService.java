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
            return null;
        });
    }
}
