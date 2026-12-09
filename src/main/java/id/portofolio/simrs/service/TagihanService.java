package id.portofolio.simrs.service;

import id.portofolio.simrs.dto.BayarTagihanRequest;
import id.portofolio.simrs.dto.TagihanItemRequest;
import id.portofolio.simrs.entity.Kunjungan;
import id.portofolio.simrs.entity.Tagihan;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

/**
 * Tagihan satu kunjungan. Tagihan dibuat malas (saat pertama dibuka atau
 * diisi) agar kunjungan yang belum menyentuh kasir tidak meninggalkan
 * dokumen kosong. Setelah LUNAS, isinya dikunci.
 */
public class TagihanService {

    private final Database db;

    @Inject
    public TagihanService(Database db) {
        this.db = db;
    }

    public Tagihan ambil(String kodeBooking) {
        return db.tx(em -> muatAtauBuat(em, KunjunganService.cariKunjungan(em, kodeBooking)));
    }

    /** Tambah satu baris biaya. Hanya boleh selama tagihan belum lunas. */
    public Tagihan tambahItem(String kodeBooking, TagihanItemRequest req) {
        return db.tx(em -> {
            Tagihan t = muatAtauBuat(em, KunjunganService.cariKunjungan(em, kodeBooking));
            if (t.sudahLunas()) {
                throw ApiException.conflict("Tagihan sudah lunas dan tidak bisa diubah");
            }
            t.tambahItem(req.keterangan(), req.kategori(), req.harga());
            em.flush();
            return t;
        });
    }

    /** Lunasi tagihan. Melunasi dua kali adalah konflik, bukan diam-diam diterima. */
    public Tagihan bayar(String kodeBooking, BayarTagihanRequest req) {
        if (!Boolean.TRUE.equals(req.lunas())) {
            throw ApiException.badRequest("Saat ini hanya mendukung pelunasan penuh (lunas=true)");
        }
        return db.tx(em -> {
            Tagihan t = muatAtauBuat(em, KunjunganService.cariKunjungan(em, kodeBooking));
            if (t.sudahLunas()) {
                throw ApiException.conflict("Tagihan sudah lunas");
            }
            t.lunaskan();
            em.flush();
            return t;
        });
    }

    private static Tagihan muatAtauBuat(EntityManager em, Kunjungan k) {
        Tagihan ada = em.createQuery("""
                        select distinct t from Tagihan t
                        left join fetch t.item
                        where t.kunjungan = :k""", Tagihan.class)
                .setParameter("k", k)
                .getResultStream().findFirst().orElse(null);
        if (ada != null) return ada;

        Tagihan baru = new Tagihan(k);
        em.persist(baru);
        return baru;
    }
}
