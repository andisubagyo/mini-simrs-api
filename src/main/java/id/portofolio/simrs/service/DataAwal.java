package id.portofolio.simrs.service;

import id.portofolio.simrs.entity.Poli;

/** Mengisi data master poli saat aplikasi pertama kali jalan. */
public final class DataAwal {

    private DataAwal() { }

    public static void isi(Database db) {
        db.tx(em -> {
            Long ada = em.createQuery("select count(p) from Poli p", Long.class).getSingleResult();
            if (ada == 0) {
                em.persist(new Poli("UMU", "Poli Umum", 50));
                em.persist(new Poli("INT", "Poli Penyakit Dalam", 30));
                em.persist(new Poli("ANA", "Poli Anak", 30));
                em.persist(new Poli("OBG", "Poli Kandungan", 25));
                em.persist(new Poli("GIG", "Poli Gigi", 20));
            }
            return null;
        });
    }
}
