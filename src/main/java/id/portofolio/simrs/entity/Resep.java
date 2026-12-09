package id.portofolio.simrs.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Satu baris obat pada resep kunjungan.
 * <p>Resep menempel pada kunjungan, bukan langsung ke pasien, agar jelas
 * siapa dokter yang menulis dan untuk episode layanan yang mana. Baris resep
 * tidak diubah setelah kunjungan selesai — rekam medis bukan draf.</p>
 */
@Entity
@Table(name = "resep")
public class Resep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "kunjungan_id")
    @JsonIgnore
    private Kunjungan kunjungan;

    @Column(nullable = false, length = 150)
    private String obat;

    /** Dosis dalam bentuk yang ditulis dokter, mis. "3x1" atau "500 mg 2x sehari". */
    @Column(nullable = false, length = 50)
    private String dosis;

    @Column(nullable = false)
    private int jumlah;

    @Column(name = "aturan_pakai", length = 100)
    private String aturanPakai;

    @Column(name = "dibuat_pada", nullable = false)
    private LocalDateTime dibuatPada = LocalDateTime.now();

    protected Resep() { }

    public Resep(Kunjungan kunjungan, String obat, String dosis, int jumlah, String aturanPakai) {
        this.kunjungan = kunjungan;
        this.obat = obat;
        this.dosis = dosis;
        this.jumlah = jumlah;
        this.aturanPakai = aturanPakai;
    }

    public Long getId() { return id; }
    public String getObat() { return obat; }
    public String getDosis() { return dosis; }
    public int getJumlah() { return jumlah; }
    public String getAturanPakai() { return aturanPakai; }
    public LocalDateTime getDibuatPada() { return dibuatPada; }
}
