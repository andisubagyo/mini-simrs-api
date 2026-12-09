package id.portofolio.simrs.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Tagihan satu kunjungan (satu episode layanan).
 * <p>Status hanya BELUM_DIBAYAR atau LUNAS; setelah LUNAS tagihan dikunci
 * agar total yang sudah diserahkan ke kasir tidak berubah diam-diam.</p>
 */
@Entity
@Table(name = "tagihan", uniqueConstraints = @UniqueConstraint(columnNames = "kunjungan_id"))
public class Tagihan {

    public enum Status { BELUM_DIBAYAR, LUNAS }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "kunjungan_id")
    @JsonIgnore
    private Kunjungan kunjungan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Status status = Status.BELUM_DIBAYAR;

    @OneToMany(mappedBy = "tagihan", cascade = CascadeType.PERSIST)
    @OrderBy("dibuatPada, id")
    private List<TagihanItem> item = new ArrayList<>();

    @Column(name = "dibayar_pada")
    private LocalDateTime dibayarPada;

    @Column(name = "dibuat_pada", nullable = false)
    private LocalDateTime dibuatPada = LocalDateTime.now();

    protected Tagihan() { }

    public Tagihan(Kunjungan kunjungan) {
        this.kunjungan = kunjungan;
    }

    public Long getId() { return id; }
    public Status getStatus() { return status; }
    public LocalDateTime getDibayarPada() { return dibayarPada; }
    public LocalDateTime getDibuatPada() { return dibuatPada; }
    public String getKodeBooking() { return kunjungan.getKodeBooking(); }

    /** Diturunkan dari kunjungan; null bila belum tercatat. */
    @Transient public PendaftaranOnline.Penjamin getPenjamin() { return kunjungan.getPenjamin(); }
    @Transient public String getNomorPolis() { return kunjungan.getNomorPolis(); }
    public List<TagihanItem> getItem() { return item; }

    /** Total rupiah seluruh baris biaya. */
    public long getTotal() {
        return item.stream().mapToLong(TagihanItem::getHarga).sum();
    }

    public boolean sudahLunas() { return status == Status.LUNAS; }

    public void tambahItem(String keterangan, TagihanItem.Kategori kategori, long harga) {
        item.add(new TagihanItem(this, keterangan, kategori, harga));
    }

    public void lunaskan() {
        this.status = Status.LUNAS;
        this.dibayarPada = LocalDateTime.now();
    }
}
