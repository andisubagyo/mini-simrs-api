package id.portofolio.simrs.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.Persistence;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Pembungkus EntityManagerFactory. Setiap operasi berjalan dalam satu transaksi;
 * jika terjadi error, transaksi di-rollback otomatis.
 * <p>Skema database disiapkan lebih dulu oleh {@link Migrasi} dengan autoCommit
 * aktif, karena Flyway mengelola transaksinya sendiri.</p>
 */
public class Database implements AutoCloseable {

    public static final String URL_DEFAULT = "jdbc:h2:mem:simrs;DB_CLOSE_DELAY=-1";

    private final EntityManagerFactory emf;

    public Database() {
        this(overrideDariEnv());
    }

    public Database(Map<String, String> properties) {
        String url = properties.getOrDefault("jakarta.persistence.jdbc.url", URL_DEFAULT);
        String user = properties.getOrDefault("jakarta.persistence.jdbc.user", "sa");
        String password = properties.getOrDefault("jakarta.persistence.jdbc.password", "");

        // H2 in-memory adalah mode bawaan/demo (data memang hilang saat berhenti):
        // migrasi otomatis. Database lain dianggap nyata — hanya dimigrasi bila
        // DB_MIGRATE=true, selain itu skema diverifikasi cocok.
        Migrasi.jalankan(url, user, password, Migrasi.databaseNyata(url));

        // Skema dikelola Flyway; Hibernate tidak boleh membuat/mengubah tabel.
        Map<String, String> denganSkema = new HashMap<>(properties);
        denganSkema.put("hibernate.hbm2ddl.auto", "none");
        this.emf = Persistence.createEntityManagerFactory("simrsPU", denganSkema);
    }

    public <T> T tx(Function<EntityManager, T> kerja) {
        EntityManager em = emf.createEntityManager();
        EntityTransaction tx = em.getTransaction();
        try {
            tx.begin();
            T hasil = kerja.apply(em);
            tx.commit();
            return hasil;
        } catch (RuntimeException e) {
            if (tx.isActive()) tx.rollback();
            throw e;
        } finally {
            em.close();
        }
    }

    /** Memungkinkan ganti database (mis. MySQL/PostgreSQL) tanpa ubah kode. */
    private static Map<String, String> overrideDariEnv() {
        Map<String, String> p = new HashMap<>();
        putIfSet(p, "jakarta.persistence.jdbc.url", "DB_URL");
        putIfSet(p, "jakarta.persistence.jdbc.user", "DB_USER");
        putIfSet(p, "jakarta.persistence.jdbc.password", "DB_PASSWORD");
        putIfSet(p, "jakarta.persistence.jdbc.driver", "DB_DRIVER");
        return p;
    }

    private static void putIfSet(Map<String, String> p, String key, String env) {
        String v = System.getenv(env);
        if (v != null && !v.isBlank()) p.put(key, v);
    }

    @Override
    public void close() {
        if (emf.isOpen()) emf.close();
    }
}
