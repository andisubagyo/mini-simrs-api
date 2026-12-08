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
 */
public class Database implements AutoCloseable {

    private final EntityManagerFactory emf;

    public Database() {
        this(overrideDariEnv());
    }

    public Database(Map<String, String> properties) {
        this.emf = Persistence.createEntityManagerFactory("simrsPU", properties);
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
        if (System.getenv("DB_URL") != null) {
            // database sungguhan: jangan hapus data, cukup tambahkan tabel/kolom yang belum ada
            p.put("hibernate.hbm2ddl.auto", "update");
        }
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
