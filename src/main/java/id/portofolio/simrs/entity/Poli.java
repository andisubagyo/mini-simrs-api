package id.portofolio.simrs.entity;

import jakarta.persistence.*;

/** Poliklinik rawat jalan beserta kuota antrean per hari. */
@Entity
@Table(name = "poli")
public class Poli {

    @Id
    @Column(length = 3)
    private String kode;          // contoh: INT, ANA, GIG

    @Column(nullable = false, length = 50)
    private String nama;

    @Column(name = "kuota_harian", nullable = false)
    private int kuotaHarian;

    protected Poli() { }

    public Poli(String kode, String nama, int kuotaHarian) {
        this.kode = kode;
        this.nama = nama;
        this.kuotaHarian = kuotaHarian;
    }

    public String getKode() { return kode; }
    public String getNama() { return nama; }
    public int getKuotaHarian() { return kuotaHarian; }

    public void ubah(String nama, int kuotaHarian) {
        this.nama = nama;
        this.kuotaHarian = kuotaHarian;
    }
}
