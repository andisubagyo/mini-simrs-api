package id.portofolio.simrs.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

/**
 * Antrean pasien ke poli pada tanggal tertentu.
 * Konsepnya meniru Antrean Online BPJS: ada kode booking, nomor antrean, dan status.
 */
@Entity
@Table(name = "antrean",
       uniqueConstraints = @UniqueConstraint(
               columnNames = {"pasien_id", "poli_kode", "tanggal", "slot_aktif"}))
public class Antrean {

    public enum Status {
        MENUNGGU, DIPANGGIL, DILAYANI, SELESAI, BATAL;

        /** Alur status yang diizinkan, supaya data antrean tidak bisa "loncat". */
        private static final Map<Status, Set<Status>> TRANSISI = Map.of(
                MENUNGGU, Set.of(DIPANGGIL, BATAL),
                DIPANGGIL, Set.of(DILAYANI, MENUNGGU, BATAL),
                DILAYANI, Set.of(SELESAI),
                SELESAI, Set.of(),
                BATAL, Set.of());

        public boolean bisaKe(Status tujuan) {
            return TRANSISI.get(this).contains(tujuan);
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JsonIgnore
    private Long id;

    @Column(name = "kode_booking", nullable = false, unique = true, length = 20)
    private String kodeBooking;

    @Column(name = "nomor_antrean", nullable = false, length = 10)
    private String nomorAntrean;      // contoh: INT-003

    @Column(name = "angka_antrean", nullable = false)
    private int angkaAntrean;

    @ManyToOne(optional = false)
    @JoinColumn(name = "pasien_id")
    private Pasien pasien;

    @ManyToOne(optional = false)
    @JoinColumn(name = "poli_kode")
    private Poli poli;

    /**
     * Sesi dokter tempat antrean ini diambil. Nullable hanya untuk kompatibilitas
     * data lama; pendaftaran baru wajib menyertakannya bila poli punya jadwal.
     */
    @ManyToOne
    @JoinColumn(name = "jadwal_id")
    private JadwalDokter jadwal;

    @Column(nullable = false)
    private LocalDate tanggal;

    @Column(name = "jenis_pasien", nullable = false, length = 10)
    private String jenisPasien;       // JKN atau UMUM

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.MENUNGGU;

    /**
     * Penanda untuk unique constraint gabungan.
     * <p>Pasien boleh punya banyak antrean BATAL di poli & tanggal yang sama
     * (mis. daftar, batal, daftar lagi), tetapi hanya satu antrean non-BATAL.
     * Antrean aktif memakai nilai 0; antrean BATAL memakai id-nya sendiri
     * (unik per baris), sehingga baris-baris BATAL tidak pernah dianggap duplikat.
     * Nilai NULL tidak dipakai karena di SQL NULL tidak pernah bentrok — itu
     * justru akan membiarkan dua antrean aktif lolos.</p>
     */
    @Column(name = "slot_aktif", nullable = false)
    private long slotAktif = 0;

    @Column(name = "dibuat_pada", nullable = false)
    private LocalDateTime dibuatPada = LocalDateTime.now();

    @Column(name = "diperbarui_pada")
    private LocalDateTime diperbaruiPada;

    public Long getId() { return id; }
    public String getKodeBooking() { return kodeBooking; }
    public void setKodeBooking(String kodeBooking) { this.kodeBooking = kodeBooking; }
    public String getNomorAntrean() { return nomorAntrean; }
    public void setNomorAntrean(String nomorAntrean) { this.nomorAntrean = nomorAntrean; }
    public int getAngkaAntrean() { return angkaAntrean; }
    public void setAngkaAntrean(int angkaAntrean) { this.angkaAntrean = angkaAntrean; }
    public Pasien getPasien() { return pasien; }
    public void setPasien(Pasien pasien) { this.pasien = pasien; }
    public Poli getPoli() { return poli; }
    public void setPoli(Poli poli) { this.poli = poli; }
    public JadwalDokter getJadwal() { return jadwal; }
    public void setJadwal(JadwalDokter jadwal) { this.jadwal = jadwal; }

    /** Dokter yang melayani antrean ini (diturunkan dari sesi jadwal). */
    @Transient
    public Dokter getDokter() { return jadwal == null ? null : jadwal.getDokter(); }

    @Transient
    public Long getJadwalId() { return jadwal == null ? null : jadwal.getId(); }
    public LocalDate getTanggal() { return tanggal; }
    public void setTanggal(LocalDate tanggal) { this.tanggal = tanggal; }
    public String getJenisPasien() { return jenisPasien; }
    public void setJenisPasien(String jenisPasien) { this.jenisPasien = jenisPasien; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) {
        this.status = status;
        // Membatalkan antrean melepas slot pasien (lihat unique constraint).
        this.slotAktif = status == Status.BATAL ? id : 0L;
        this.diperbaruiPada = LocalDateTime.now();
    }
    public LocalDateTime getDibuatPada() { return dibuatPada; }
    public LocalDateTime getDiperbaruiPada() { return diperbaruiPada; }
}
