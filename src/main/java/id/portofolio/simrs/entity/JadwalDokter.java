package id.portofolio.simrs.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Satu sesi praktik dokter: poli + dokter + hari + jam + kuota sesi.
 * <p>Antrean terikat ke sesi ini, bukan sekadar ke poli, sehingga nomor hanya
 * bisa diambil pada hari dokter benar-benar praktik dan kuota dihitung per sesi.</p>
 */
@Entity
@Table(name = "jadwal_dokter",
       uniqueConstraints = @UniqueConstraint(
               columnNames = {"dokter_id", "poli_kode", "hari", "jam_mulai"}))
public class JadwalDokter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "dokter_id")
    private Dokter dokter;

    @ManyToOne(optional = false)
    @JoinColumn(name = "poli_kode")
    private Poli poli;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 9)
    private DayOfWeek hari;

    @Column(name = "jam_mulai", nullable = false)
    private LocalTime jamMulai;

    @Column(name = "jam_selesai", nullable = false)
    private LocalTime jamSelesai;

    @Column(nullable = false)
    private int kuota;

    protected JadwalDokter() { }

    public JadwalDokter(Dokter dokter, Poli poli, DayOfWeek hari,
                        LocalTime jamMulai, LocalTime jamSelesai, int kuota) {
        this.dokter = dokter;
        this.poli = poli;
        this.hari = hari;
        this.jamMulai = jamMulai;
        this.jamSelesai = jamSelesai;
        this.kuota = kuota;
    }

    public Long getId() { return id; }
    public Dokter getDokter() { return dokter; }
    public Poli getPoli() { return poli; }

    /** Nama hari dalam bahasa Indonesia untuk tampilan. */
    public String getHari() {
        return switch (hari) {
            case MONDAY -> "SENIN";
            case TUESDAY -> "SELASA";
            case WEDNESDAY -> "RABU";
            case THURSDAY -> "KAMIS";
            case FRIDAY -> "JUMAT";
            case SATURDAY -> "SABTU";
            case SUNDAY -> "MINGGU";
        };
    }

    @JsonIgnore
    public java.time.DayOfWeek getHariEnum() { return hari; }

    @JsonIgnore
    public LocalTime getJamMulai() { return jamMulai; }
    @JsonIgnore
    public LocalTime getJamSelesai() { return jamSelesai; }

    public String getJam() {
        return jamMulai.toString() + "-" + jamSelesai.toString();
    }

    public int getKuota() { return kuota; }

    public void ubah(Dokter dokter, Poli poli, DayOfWeek hari,
                     LocalTime jamMulai, LocalTime jamSelesai, int kuota) {
        this.dokter = dokter;
        this.poli = poli;
        this.hari = hari;
        this.jamMulai = jamMulai;
        this.jamSelesai = jamSelesai;
        this.kuota = kuota;
    }

    /** True bila sesi ini berlangsung pada hari tersebut. */
    public boolean berlakuPada(LocalDate tanggal) {
        return tanggal.getDayOfWeek() == hari;
    }
}
