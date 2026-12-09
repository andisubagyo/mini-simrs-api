package id.portofolio.simrs.service;

import id.portofolio.simrs.entity.Poli;
import java.util.Arrays;
import org.flywaydb.core.Flyway;

/**
 * Menyiapkan skema database lewat migrasi Flyway, bukan lagi
 * {@code hibernate.hbm2ddl.auto}. Perbedaan per lingkungan:
 * <ul>
 *   <li><b>H2</b> (bawaan, in-memory): migrasi dijalankan otomatis.</li>
 *   <li><b>DB_URL</b> (database sungguhan): migrasi hanya dijalankan bila
 *       {@code DB_MIGRATE=true}; selain itu skema diverifikasi cocok
 *       ({@code validate}) sehingga kesalahan konfigurasi ketahuan, bukan
 *       diam-diam mengubah/menghapus data.</li>
 * </ul>
 */
public final class Migrasi {

    private Migrasi() { }

    public record Hasil(int jumlahDiterapkan, boolean sudahTerbaru) { }

    /** True untuk database yang datanya sungguh-sungguh harus dijaga. */
    public static boolean databaseNyata(String url) {
        String u = url == null ? "" : url.toLowerCase();
        return !(u.startsWith("jdbc:h2:mem") || u.startsWith("jdbc:h2:file:./target"));
    }

    public static Hasil jalankan(String url, String user, String password, boolean databaseSungguhan) {
        return jalankan(url, user, password, databaseSungguhan, "classpath:db/migration");
    }

    public static Hasil jalankan(String url, String user, String password,
                                 boolean databaseSungguhan, String lokasi) {
        Flyway flyway = Flyway.configure()
                .dataSource(url, user, password)
                .locations(lokasi)
                .load();

        if (databaseSungguhan && !"true".equalsIgnoreCase(System.getenv("DB_MIGRATE"))) {
            flyway.validate();
            return new Hasil(0, flyway.info().pending().length == 0);
        }

        int diterapkan = flyway.migrate().migrationsExecuted;
        return new Hasil(diterapkan, flyway.info().pending().length == 0);
    }

    /** Isi data master poli bila tabel masih kosong (aman dijalankan berkali-kali). */
    public static void isiPoliBilaKosong(Database db) {
        db.tx(em -> {
            Long ada = em.createQuery("select count(p) from Poli p", Long.class).getSingleResult();
            if (ada == 0) {
                em.persist(new Poli("UMU", "Poli Umum", 50));
                em.persist(new Poli("INT", "Poli Penyakit Dalam", 30));
                em.persist(new Poli("ANA", "Poli Anak", 30));
                em.persist(new Poli("OBG", "Poli Kandungan", 25));
                em.persist(new Poli("GIG", "Poli Gigi", 20));
                em.persist(new Poli("KIA", "Klinik KIA", 30));
                em.persist(new Poli("ORT", "Spesialis Ortopedi dan Traumatologi", 25));
                em.persist(new Poli("LAK", "Klinik Laktasi", 20));
                em.persist(new Poli("PAR", "Spesialis Paru", 25));
                em.persist(new Poli("BED", "Spesialis Bedah", 25));
                em.persist(new Poli("VAK", "Klinik Vaksin", 40));
                em.persist(new Poli("BMI", "Spesialis Bedah Mulut", 20));
                em.persist(new Poli("KGJ", "Spesialis Konservasi Gigi", 20));
                em.persist(new Poli("JAN", "Spesialis Jantung dan Pembuluh Darah", 25));
                em.persist(new Poli("MTA", "Spesialis Mata", 25));
                em.persist(new Poli("PSI", "Psikolog Klinis", 20));
                em.persist(new Poli("SAR", "Spesialis Saraf", 25));
                em.persist(new Poli("THT", "Spesialis THT", 25));
            }
            return null;
        });
        JadwalService.isiAwal(db);
    }
}
