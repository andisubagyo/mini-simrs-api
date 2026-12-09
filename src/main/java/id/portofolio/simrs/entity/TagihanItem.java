package id.portofolio.simrs.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Satu baris biaya pada tagihan kunjungan (mis. konsultasi, obat, tindakan).
 * <p>Baris biaya dicatat terpisah dari tagihan agar total bisa dihitung dan
 * diperiksa ulang; harga disimpan saat transaksi, bukan diambil dari master
 * yang bisa berubah kemudian.</p>
 */
@Entity
@Table(name = "tagihan_item")
public class TagihanItem {

    public enum Kategori { KONSULTASI, OBAT, TINDAKAN, ADMINISTRASI }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "tagihan_id")
    @JsonIgnore
    private Tagihan tagihan;

    @Column(nullable = false, length = 150)
    private String keterangan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Kategori kategori;

    /** Harga satuan dalam rupiah (bilangan bulat, tanpa desimal). */
    @Column(nullable = false)
    private long harga;

    @Column(name = "dibuat_pada", nullable = false)
    private LocalDateTime dibuatPada = LocalDateTime.now();

    protected TagihanItem() { }

    public TagihanItem(Tagihan tagihan, String keterangan, Kategori kategori, long harga) {
        this.tagihan = tagihan;
        this.keterangan = keterangan;
        this.kategori = kategori;
        this.harga = harga;
    }

    public Long getId() { return id; }
    public String getKeterangan() { return keterangan; }
    public Kategori getKategori() { return kategori; }
    public long getHarga() { return harga; }
    public LocalDateTime getDibuatPada() { return dibuatPada; }
}
