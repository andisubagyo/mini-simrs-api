package id.portofolio.simrs.service;

import id.portofolio.simrs.entity.AuditLog;
import id.portofolio.simrs.entity.AuditLog.Aksi;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import java.util.List;

/** Pencatatan jejak audit. Selalu dipanggil di dalam transaksi bisnis yang sama. */
public class AuditService {

    private final Database db;

    @Inject
    public AuditService(Database db) {
        this.db = db;
    }

    /**
     * Catat satu aksi. {@code kunci} adalah kunci bisnis (no RM / kode booking),
     * {@code keterangan} ringkasan perubahan — jangan pernah taruh NIK/BPJS penuh.
     */
    public void catat(String aktor, Aksi aksi, String entitas, String kunci, String keterangan) {
        db.tx(em -> {
            em.persist(new AuditLog(aktor, aksi, entitas, kunci, keterangan));
            return null;
        });
    }

    public List<AuditLog> daftar(int ukuran) {
        return db.tx(em -> em.createQuery(
                        "select a from AuditLog a order by a.id desc", AuditLog.class)
                .setMaxResults(Math.max(1, Math.min(ukuran, 200)))
                .getResultList());
    }

    /** Versi yang memakai EntityManager transaksi pemanggil (agar atomik). */
    public static void catat(EntityManager em, String aktor, Aksi aksi, String entitas,
                             String kunci, String keterangan) {
        em.persist(new AuditLog(aktor, aksi, entitas, kunci, keterangan));
    }
}
