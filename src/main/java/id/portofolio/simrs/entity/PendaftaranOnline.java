package id.portofolio.simrs.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Permintaan pendaftaran online dari pasien, menunggu konfirmasi petugas.
 * <p>Alur: pasien mengajukan (MENUNGGU_KONFIRMASI) lalu petugas mengonfirmasi
 * (membuat {@link Antrean}) atau menolak. Satu permintaan tertunda per NIK +
 * poli + tanggal ditegakkan lewat unique index {@code slot_pending}.</p>
 */
@Entity
@Table(name = "pendaftaran_online",
       uniqueConstraints = @UniqueConstraint(
               columnNames = {"nik", "poli_kode", "tanggal", "slot_pending"}))
public class PendaftaranOnline {

    public enum Status { MENUNGGU_KONFIRMASI, DIKONFIRMASI, DITOLAK }

    /** Penjamin pembayaran yang dipilih pasien saat mengajukan. */
    public enum Penjamin { TUNAI, BPJS, ASURANSI }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JsonIgnore
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String kode;

    @Column(nullable = false, length = 100)
    private String nama;

    @Column(nullable = false, length = 16)
    private String nik;

    @Column(name = "no_bpjs", length = 13)
    private String noBpjs;

    @Column(name = "no_hp", length = 15)
    private String noHp;

    @Enumerated(EnumType.STRING)
    @Column(name = "jenis_kelamin", nullable = false, length = 1)
    private Pasien.JenisKelamin jenisKelamin;

    @Column(name = "tanggal_lahir", nullable = false)
    private LocalDate tanggalLahir;

    @ManyToOne(optional = false)
    @JoinColumn(name = "poli_kode")
    private Poli poli;

    @ManyToOne
    @JoinColumn(name = "jadwal_id")
    private JadwalDokter jadwal;

    @Column(nullable = false)
    private LocalDate tanggal;

    @Column(nullable = false, length = 500)
    private String keluhan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Penjamin penjamin;

    @Column(name = "nomor_polis", length = 30)
    private String nomorPolis;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.MENUNGGU_KONFIRMASI;

    @Column(name = "alasan_tolak", length = 255)
    private String alasanTolak;

    /**
     * Penanda untuk unique index gabungan.
     * <p>Selama MENUNGGU_KONFIRMASI bernilai 0, sehingga NIK + poli + tanggal
     * yang sama tidak bisa punya dua permintaan tertunda. Begitu selesai
     * (DIKONFIRMASI/DITOLAK) nilainya menjadi id baris itu sendiri (unik per
     * baris), sehingga permintaan berikutnya boleh masuk. Pola sama dengan
     * {@code Antrean.slotAktif}; NULL sengaja tidak dipakai karena NULL tidak
     * pernah bentrok di SQL.</p>
     */
    @Column(name = "slot_pending", nullable = false)
    private long slotPending = 0;

    /** Antrean hasil konfirmasi; satu arah, boleh null sampai dikonfirmasi. */
    @OneToOne
    @JoinColumn(name = "antrean_id")
    private Antrean antrean;

    @Column(name = "dibuat_pada", nullable = false)
    private LocalDateTime dibuatPada = LocalDateTime.now();

    @Column(name = "ditangani_pada")
    private LocalDateTime ditanganiPada;

    @Column(name = "ditangani_oleh", length = 50)
    private String ditanganiOleh;

    protected PendaftaranOnline() { }

    public PendaftaranOnline(String nama, String nik, String noBpjs, String noHp,
                             Pasien.JenisKelamin jenisKelamin, LocalDate tanggalLahir,
                             LocalDate tanggal, String keluhan,
                             Penjamin penjamin, String nomorPolis) {
        this.nama = nama;
        this.nik = nik;
        this.noBpjs = noBpjs;
        this.noHp = noHp;
        this.jenisKelamin = jenisKelamin;
        this.tanggalLahir = tanggalLahir;
        this.tanggal = tanggal;
        this.keluhan = keluhan;
        this.penjamin = penjamin;
        this.nomorPolis = nomorPolis;
    }

    public Long getId() { return id; }
    public String getKode() { return kode; }
    public void setKode(String kode) { this.kode = kode; }
    public String getNama() { return nama; }
    public String getNik() { return nik; }
    public String getNoBpjs() { return noBpjs; }
    public String getNoHp() { return noHp; }
    public Pasien.JenisKelamin getJenisKelamin() { return jenisKelamin; }
    public LocalDate getTanggalLahir() { return tanggalLahir; }
    public Poli getPoli() { return poli; }
    public void setPoli(Poli poli) { this.poli = poli; }
    public JadwalDokter getJadwal() { return jadwal; }
    public void setJadwal(JadwalDokter jadwal) { this.jadwal = jadwal; }
    public LocalDate getTanggal() { return tanggal; }
    public String getKeluhan() { return keluhan; }
    public Penjamin getPenjamin() { return penjamin; }
    public String getNomorPolis() { return nomorPolis; }
    public Status getStatus() { return status; }
    public String getAlasanTolak() { return alasanTolak; }
    public Antrean getAntrean() { return antrean; }
    public void setAntrean(Antrean antrean) { this.antrean = antrean; }
    public String getDitanganiOleh() { return ditanganiOleh; }
    public LocalDateTime getDitanganiPada() { return ditanganiPada; }
    public LocalDateTime getDibuatPada() { return dibuatPada; }

    /**
     * Satu-satunya tempat status diubah, supaya {@code slotPending} tidak
     * pernah melenceng dari status: 0 selama menunggu, id sendiri setelah
     * ditangani (lihat unique index).
     */
    public void ubahStatus(Status baru) {
        this.status = baru;
        this.slotPending = baru == Status.MENUNGGU_KONFIRMASI ? 0L : id;
        this.ditanganiPada = LocalDateTime.now();
    }

    public void konfirmasi(Antrean a, String oleh) {
        this.antrean = a;
        this.ditanganiOleh = oleh;
        ubahStatus(Status.DIKONFIRMASI);
    }

    public void tolak(String alasan, String oleh) {
        this.alasanTolak = alasan;
        this.ditanganiOleh = oleh;
        ubahStatus(Status.DITOLAK);
    }
}
