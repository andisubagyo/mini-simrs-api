package id.portofolio.simrs.entity;

import jakarta.persistence.*;

/** Dokter yang praktik di poliklinik. */
@Entity
@Table(name = "dokter")
public class Dokter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Long id;

    @Column(name = "kode_dokter", nullable = false, unique = true, length = 10)
    private String kodeDokter;

    @Column(nullable = false, length = 100)
    private String nama;

    @Column(name = "spesialisasi", length = 60)
    private String spesialisasi;

    @Column(name = "no_sip", length = 30)
    private String noSip;

    @Column(nullable = false)
    private boolean aktif = true;

    protected Dokter() { }

    public Dokter(String kodeDokter, String nama, String spesialisasi, String noSip) {
        this.kodeDokter = kodeDokter;
        this.nama = nama;
        this.spesialisasi = spesialisasi;
        this.noSip = noSip;
    }

    public Long getId() { return id; }
    public String getKodeDokter() { return kodeDokter; }
    public String getNama() { return nama; }
    public String getSpesialisasi() { return spesialisasi; }
    public String getNoSip() { return noSip; }
    public boolean isAktif() { return aktif; }

    public void ubah(String nama, String spesialisasi, String noSip) {
        this.nama = nama;
        this.spesialisasi = spesialisasi;
        this.noSip = noSip;
    }

    public void setAktif(boolean aktif) { this.aktif = aktif; }
}
