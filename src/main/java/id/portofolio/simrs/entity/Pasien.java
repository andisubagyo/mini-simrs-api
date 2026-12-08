package id.portofolio.simrs.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Data induk pasien. Nomor rekam medis (noRm) dibuat otomatis oleh sistem. */
@Entity
@Table(name = "pasien")
public class Pasien {

    public enum JenisKelamin { L, P }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JsonIgnore
    private Long id;

    @Column(name = "no_rm", unique = true, length = 12)
    private String noRm;

    @Column(nullable = false, unique = true, length = 16)
    private String nik;

    @Column(name = "no_bpjs", unique = true, length = 13)
    private String noBpjs;

    /**
     * Bila true, NIK & nomor BPJS disamarkan saat diserialisasi ke JSON.
     * Diisi oleh resource sesuai peran peminta (lihat PasienResource), agar
     * peran yang tidak membutuhkan PII penuh tidak melihatnya. Tidak disimpan
     * ke database.
     */
    @Transient
    @JsonIgnore
    private boolean piiDisamarkan;

    @Column(nullable = false, length = 100)
    private String nama;

    @Enumerated(EnumType.STRING)
    @Column(name = "jenis_kelamin", nullable = false, length = 1)
    private JenisKelamin jenisKelamin;

    @Column(name = "tanggal_lahir", nullable = false)
    private LocalDate tanggalLahir;

    @Column(length = 255)
    private String alamat;

    @Column(name = "no_hp", length = 15)
    private String noHp;

    @Column(name = "dibuat_pada", nullable = false)
    private LocalDateTime dibuatPada = LocalDateTime.now();

    public Long getId() { return id; }
    public String getNoRm() { return noRm; }
    public void setNoRm(String noRm) { this.noRm = noRm; }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getNikAsli() { return nik; }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getNoBpjsAsli() { return noBpjs; }
    public String getNik() { return piiDisamarkan ? samar(nik, 4) : nik; }
    public void setNik(String nik) { this.nik = nik; }
    public String getNoBpjs() { return piiDisamarkan ? samar(noBpjs, 4) : noBpjs; }
    public void setNoBpjs(String noBpjs) { this.noBpjs = noBpjs; }

    /** False = peran ini boleh melihat NIK & nomor BPJS apa adanya. */
    public void samarkanPii(boolean samarkan) { this.piiDisamarkan = samarkan; }

    private static String samar(String nilai, int tampakDepan) {
        if (nilai == null || nilai.isBlank()) return nilai;
        int depan = Math.min(tampakDepan, nilai.length() / 2);
        return nilai.substring(0, depan) + "*".repeat(nilai.length() - depan);
    }
    public String getNama() { return nama; }
    public void setNama(String nama) { this.nama = nama; }
    public JenisKelamin getJenisKelamin() { return jenisKelamin; }
    public void setJenisKelamin(JenisKelamin jenisKelamin) { this.jenisKelamin = jenisKelamin; }
    public LocalDate getTanggalLahir() { return tanggalLahir; }
    public void setTanggalLahir(LocalDate tanggalLahir) { this.tanggalLahir = tanggalLahir; }
    public String getAlamat() { return alamat; }
    public void setAlamat(String alamat) { this.alamat = alamat; }
    public String getNoHp() { return noHp; }
    public void setNoHp(String noHp) { this.noHp = noHp; }
    public LocalDateTime getDibuatPada() { return dibuatPada; }
}
