package id.portofolio.simrs.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Kunjungan pasien (encounter): catatan layanan klinis yang dibuka saat antrean
 * mulai DILAYANI dan ditutup saat pelayanan selesai.
 * <p>Antrean menjawab "siapa menunggu"; kunjungan menjawab "apa yang terjadi
 * selama pelayanan". Resep, tindakan, dan tagihan nantinya menempel di sini.</p>
 */
@Entity
@Table(name = "kunjungan",
       uniqueConstraints = @UniqueConstraint(columnNames = "antrean_id"))
public class Kunjungan {

    public enum Status { BERLANGSUNG, SELESAI, BATAL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "antrean_id")
    @JsonIgnore
    private Antrean antrean;

    public enum Jenis { RAWAT_JALAN, RAWAT_INAP, IGD }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Jenis jenis = Jenis.RAWAT_JALAN;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Status status = Status.BERLANGSUNG;

    /** Keluhan utama saat datang, diisi dokter/perawat. */
    @Column(length = 500)
    private String keluhan;

    /** Kode ICD-10, mis. A91 (dengue) atau J06.9. */
    @Column(length = 10)
    private String diagnosis;

    @Column(length = 1000)
    private String catatan;

    /** Penjamin pembayaran saat kunjungan dibuka (snapshot, bukan rujukan hidup). */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private PendaftaranOnline.Penjamin penjamin;

    @Column(name = "nomor_polis", length = 30)
    private String nomorPolis;

    @Column(nullable = false)
    private LocalDateTime mulai = LocalDateTime.now();

    private LocalDateTime selesai;

    /** Baris obat yang ditulis selama kunjungan. Urutan mengikuti waktu penulisan. */
    @OneToMany(mappedBy = "kunjungan", cascade = CascadeType.PERSIST)
    @OrderBy("dibuatPada, id")
    private List<Resep> resep = new ArrayList<>();

    protected Kunjungan() { }

    public Kunjungan(Antrean antrean) {
        this.antrean = antrean;
    }

    public Long getId() { return id; }

    public Antrean getAntrean() { return antrean; }

    /** Kode booking antrean asal, ditampilkan agar mudah dicocokkan petugas. */
    public String getKodeBooking() { return antrean.getKodeBooking(); }

    public Pasien getPasien() { return antrean.getPasien(); }

    public Poli getPoli() { return antrean.getPoli(); }

    public Dokter getDokter() { return antrean.getDokter(); }

    public Jenis getJenis() { return jenis; }
    public Status getStatus() { return status; }
    public String getKeluhan() { return keluhan; }
    public String getDiagnosis() { return diagnosis; }
    public String getCatatan() { return catatan; }
    public PendaftaranOnline.Penjamin getPenjamin() { return penjamin; }
    public void setPenjamin(PendaftaranOnline.Penjamin penjamin) { this.penjamin = penjamin; }
    public String getNomorPolis() { return nomorPolis; }
    public void setNomorPolis(String nomorPolis) { this.nomorPolis = nomorPolis; }
    public LocalDateTime getMulai() { return mulai; }
    public LocalDateTime getSelesai() { return selesai; }
    public List<Resep> getResep() { return resep; }

    /** True bila resep masih boleh ditambah (kunjungan belum ditutup/dibatalkan). */
    public boolean masihBerlangsung() { return status == Status.BERLANGSUNG; }

    /** Tutup kunjungan dengan ringkasan klinis. */
    public void selesaikan(String keluhan, String diagnosis, String catatan) {
        this.keluhan = keluhan;
        this.diagnosis = diagnosis;
        this.catatan = catatan;
        this.status = Status.SELESAI;
        this.selesai = LocalDateTime.now();
    }
}
