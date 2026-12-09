package id.portofolio.simrs.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Hasil dari satu request POST yang membawa header {@code Idempotency-Key}.
 * <p>Retry dengan key yang sama mengembalikan respons tersimpan (persis),
 * sedangkan key yang sama dengan body berbeda ditolak 422. Kombinasi
 * key + sidik jari body inilah yang membedakan retry wajar dari salah pakai.</p>
 */
@Entity
@Table(name = "idempotency_record",
       uniqueConstraints = @UniqueConstraint(columnNames = {"kunci", "aktor"}),
       indexes = @Index(name = "idx_idem_waktu", columnList = "dibuat_pada"))
public class IdempotencyRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Header Idempotency-Key dari klien. */
    @Column(nullable = false, length = 100)
    private String kunci;

    /** Username pemilik key, agar key antar-petugas tidak saling bentrok. */
    @Column(nullable = false, length = 50)
    private String aktor;

    /** SHA-256 atas body request untuk mendeteksi pemakaian ulang key yang keliru. */
    @Column(name = "sidik_body", nullable = false, length = 64)
    private String sidikBody;

    @Column(name = "status_http", nullable = false)
    private int statusHttp;

    /** Body respons tersimpan (JSON). */
    @Lob
    @Column(name = "respons", nullable = false)
    private String respons;

    @Column(name = "dibuat_pada", nullable = false)
    private LocalDateTime dibuatPada = LocalDateTime.now();

    protected IdempotencyRecord() { }

    public IdempotencyRecord(String kunci, String aktor, String sidikBody, int statusHttp, String respons) {
        this.kunci = kunci;
        this.aktor = aktor;
        this.sidikBody = sidikBody;
        this.statusHttp = statusHttp;
        this.respons = respons;
    }

    public String getKunci() { return kunci; }
    public String getAktor() { return aktor; }
    public String getSidikBody() { return sidikBody; }
    public int getStatusHttp() { return statusHttp; }
    public String getRespons() { return respons; }
    public LocalDateTime getDibuatPada() { return dibuatPada; }
}
