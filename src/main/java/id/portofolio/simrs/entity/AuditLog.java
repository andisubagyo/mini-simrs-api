package id.portofolio.simrs.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Jejak audit atas perubahan data. Permenkes 24/2022 tentang Rekam Medis
 * Elektronik mewajibkan kejelasan siapa mengakses/mengubah apa dan kapan.
 * <p>Catatan ditulis di dalam transaksi bisnis yang sama; bila transaksi gagal,
 * audit ikut batal sehingga tidak ada "perubahan hantu" di catatan.</p>
 */
@Entity
@Table(name = "audit_log", indexes = @Index(name = "idx_audit_waktu", columnList = "waktu"))
public class AuditLog {

    /** Aksi CRUD yang dicatat. */
    public enum Aksi { CREATE, UPDATE, DELETE, LOGIN, LOGIN_GAGAL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDateTime waktu = LocalDateTime.now();

    /** Username pelaku; "sistem" untuk akses mesin-ke-mesin. */
    @Column(nullable = false, length = 50)
    private String aktor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Aksi aksi;

    @Column(nullable = false, length = 30)
    private String entitas;

    /** Kunci bisnis (no RM, kode booking, dll.) — bukan id internal. */
    @Column(name = "kunci", length = 40)
    private String kunci;

    /** Ringkasan perubahan yang aman dibaca; tidak memuat NIK/BPJS penuh. */
    @Column(length = 500)
    private String keterangan;

    protected AuditLog() { }

    public AuditLog(String aktor, Aksi aksi, String entitas, String kunci, String keterangan) {
        this.aktor = aktor;
        this.aksi = aksi;
        this.entitas = entitas;
        this.kunci = kunci;
        this.keterangan = keterangan;
    }

    public Long getId() { return id; }
    public LocalDateTime getWaktu() { return waktu; }
    public String getAktor() { return aktor; }
    public Aksi getAksi() { return aksi; }
    public String getEntitas() { return entitas; }
    public String getKunci() { return kunci; }
    public String getKeterangan() { return keterangan; }
}
