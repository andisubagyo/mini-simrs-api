# Tahap 1 — Wajah RS: Rencana Implementasi

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Menjadikan mini-simrs-api terasa seperti RS nyata: 18 poli + jadwal per dokter mengikuti struktur RSU Unmuh Jember, pendaftaran online (ajukan → konfirmasi petugas), dan penjamin pembayaran tercatat di kunjungan.

**Architecture:** Endpoint baru bersifat aditif di atas kontrak lama. Pendaftaran online menyimpan permintaan sendiri, dan konfirmasi memanggil ulang `AntreanService.ambilNomor` lewat varian `(EntityManager)` agar kuota, lock, dan aturan status tetap satu pintu dalam satu transaksi.

**Tech Stack:** Java 17 (target), Jakarta REST (Jersey 3 + Grizzly), Jakarta Persistence (Hibernate 6), Bean Validation, Flyway, H2/MySQL/PostgreSQL, JUnit 5 end-to-end lewat HTTP.

**Spec:** `docs/superpowers/specs/2026-12-09-tahap1-wajah-rs-design.md`

## Global Constraints

- Bentuk respons tetap `ApiResponse`: `{"metadata":{"code","message"},"response":...}`; `201` memakai `ApiResponse.created`.
- `jenisPasien` antrean tetap `JKN|UMUM` — jangan diubah.
- Halaman demo tetap **satu file** `src/main/resources/web/index.html`, tanpa build/npm; teks server selalu lewat `textContent` (`el()`).
- Nama dokter **fiktif**; hanya struktur poli & pola jam meniru situs.
- Migrasi baru **V6**; jangan mengubah V1–V5.
- Seed hanya berjalan bila tabel kosong (`isiPoliBilaKosong`).
- Pesan error berbahasa Indonesia, gaya yang sudah ada ("... wajib ...", "... tidak ditemukan").
- Setiap perubahan data penting dicatat lewat `AuditService` (versi statik `catat(em, …)` di dalam transaksi).
- PII (NIK/BPJS/HP) tidak boleh muncul di respons publik; pakai `Pasien.samarkanPii`.
- Tes end-to-end memakai port tetap & `Main.start(...)` dengan database H2 bernama, pola tes yang ada.
- `mvn test` harus hijau di akhir setiap task.

## Review Focus

Input/failure mode yang tidak dicakup tes "bahagia" dan paling mungkin menggigit pengguna:

1. Konfirmasi ganda (klik dua kali / retry tanpa `Idempotency-Key`) — harus mengembalikan antrean yang sama, bukan antrean kedua.
2. Permintaan bertanggal lampau — tidak boleh menjadi antrean bertanggal masa lalu.
3. NIK cocok pasien A tetapi BPJS cocok pasien B — tidak boleh menempelkan data ke pasien yang salah.
4. Hapus poli/jadwal yang masih dipakai — tidak boleh 500 karena pelanggaran foreign key.
5. Endpoint publik bocor: `GET /pendaftaran-online` tanpa kredensial harus 401, dan respons publik tersamar.

Setiap baris di atas punya tes di task pemilik kodenya (ditulis di task terkait).

---

## Struktur Berkas

| Berkas | Tanggung jawab |
|---|---|
| `db/migration/V6__pendaftaran_online_dan_penjamin.sql` (baru) | tabel `pendaftaran_online`, kolom penjamin & `antrean_id` |
| `entity/PendaftaranOnline.java` (baru) | entitas permintaan + enum status & penjamin |
| `entity/Kunjungan.java` (ubah) | kolom `penjamin`, `nomor_polis`, aksesor |
| `dto/PendaftaranOnlineRequest.java`, `dto/KonfirmasiPendaftaranRequest.java`, `dto/TolakPendaftaranRequest.java` (baru) | validasi input publik/petugas |
| `service/PendaftaranOnlineService.java` (baru) | submit, cek, daftar, konfirmasi, tolak |
| `service/AntreanService.java` (ubah) | varian `ambilNomor(em, …)`, tulis master poli |
| `service/PasienService.java` (ubah) | `tambahDalamTransaksi(em, …)`, `cariBerdasarkanNik/Bpjs` |
| `service/JadwalService.java` (ubah) | seed poli+dokter+jadwal baru, CRUD dokter/jadwal, `jadwalDokter(kode)` |
| `service/KunjunganService.java` (ubah) | snapshot penjamin saat buka kunjungan |
| `resource/PendaftaranOnlineResource.java` (baru) | 5 endpoint |
| `resource/PoliResource.java` (ubah) | CRUD admin |
| `resource/JadwalResource.java` (ubah) | detail dokter + jadwal per dokter + CRUD admin |
| `config/AuthFilter.java` (ubah) | aturan publik (method, pola) |
| `config/AppConfig.java` (ubah) | registrasi resource + service |
| `config/OpenApiConfig.java` (ubah) | daftar resource untuk spesifikasi |
| `web/index.html` (ubah) | mode publik daftar online, panel petugas, jadwal dokter, penjamin |
| `demo.ps1`, `README.md` (ubah) | alur baru + dokumentasi |
| `test/.../PendaftaranOnlineTest.java`, `test/.../MasterAdminTest.java` (baru) | lihat Task 8–9 |
| `test/.../ApiIntegrationTest.java`, `test/.../JadwalDokterTest.java`, `test/.../MigrasiTest.java` (ubah) | penyesuaian 18 poli, pemilihan sesi by-kriteria, kolom baru |

---

### Task 1: Migrasi V6 + entitas PendaftaranOnline

**Files:**
- Create: `src/main/resources/db/migration/V6__pendaftaran_online_dan_penjamin.sql`
- Create: `src/main/java/id/portofolio/simrs/entity/PendaftaranOnline.java`
- Modify: `src/main/java/id/portofolio/simrs/entity/Kunjungan.java`
- Test: `src/test/java/id/portofolio/simrs/MigrasiTest.java`

**Interfaces:**
- Consumes: —
- Produces:
  - `enum PendaftaranOnline.Status { MENUNGGU_KONFIRMASI, DIKONFIRMASI, DITOLAK }`
  - `enum PendaftaranOnline.Penjamin { TUNAI, BPJS, ASURANSI }`
  - `PendaftaranOnline` dengan getter: `getId():Long`, `getKode():String`, `getNama()`, `getNik()`, `getNoBpjs()`, `getNoHp()`, `getJenisKelamin():Pasien.JenisKelamin`, `getTanggalLahir():LocalDate`, `getPoli():Poli`, `getJadwal():JadwalDokter`, `getTanggal():LocalDate`, `getKeluhan()`, `getPenjamin():Penjamin`, `getNomorPolis()`, `getStatus():Status`, `getAlasanTolak()`, `getAntrean():Antrean`, `getDitanganiOleh()`, `getDitanganiPada():LocalDateTime`, `getDibuatPada():LocalDateTime`; setter `setKode`, `setPoli`, `setJadwal`, `setAntrean`; metode transisi `konfirmasi(Antrean, String oleh)`, `tolak(String alasan, String oleh)`.
  - `Kunjungan.getPenjamin():PendaftaranOnline.Penjamin`, `getNomorPolis():String`, `setPenjamin(Penjamin)`, `setNomorPolis(String)`.

- [ ] **Step 1: Tulis tes skema yang gagal**

Di `MigrasiTest`, tambah `@Test` di kelas yang sama:

```java
@Test
void skemaPendaftaranOnlineDanPenjaminAda() throws Exception {
    try (Database db = new Database(Map.of("jakarta.persistence.jdbc.url", URL))) { db.tx(em -> null); }
    try (Connection c = DriverManager.getConnection(URL, "sa", "");
         ResultSet r = c.getMetaData().getColumns(null, null, "PENDAFTARAN_ONLINE", "%")) {
        java.util.Set<String> kolom = new java.util.HashSet<>();
        while (r.next()) kolom.add(r.getString("COLUMN_NAME").toLowerCase());
        assertTrue(kolom.containsAll(java.util.List.of(
                "kode", "nik", "no_bpjs", "penjamin", "status", "slot_pending", "antrean_id")),
                "kolom pendaftaran_online tidak lengkap: " + kolom);
    }
    try (Connection c = DriverManager.getConnection(URL, "sa", "");
         ResultSet r = c.getMetaData().getColumns(null, null, "KUNJUNGAN", "%")) {
        java.util.Set<String> kolom = new java.util.HashSet<>();
        while (r.next()) kolom.add(r.getString("COLUMN_NAME").toLowerCase());
        assertTrue(kolom.containsAll(java.util.List.of("penjamin", "nomor_polis")),
                "kolom kunjungan tidak lengkap: " + kolom);
    }
}
```

- [ ] **Step 2: Jalankan tes, pastikan gagal**

Run: `mvn -q test -Dtest=MigrasiTest#skemaPendaftaranOnlineDanPenjaminAda`
Expected: FAIL — tabel/kolom tidak ada.

- [ ] **Step 3: Tulis migrasi V6**

`V6__pendaftaran_online_dan_penjamin.sql` — portabel (H2/MySQL/PostgreSQL), gaya V1–V5:

```sql
-- Pendaftaran online: permintaan pasien -> konfirmasi petugas.
-- slot_pending = 0 selama MENUNGGU_KONFIRMASI, = id saat selesai; unique index
-- di atasnya menegakkan "satu permintaan tertunda per NIK + poli + tanggal"
-- tanpa partial index yang tidak portabel (pola sama dengan antrean.slot_aktif).

create table pendaftaran_online (
    id              bigint       not null auto_increment primary key,
    kode            varchar(20)  not null unique,
    nama            varchar(100) not null,
    nik             varchar(16)  not null,
    no_bpjs         varchar(13),
    no_hp           varchar(15),
    jenis_kelamin   varchar(1)   not null check (jenis_kelamin in ('L', 'P')),
    tanggal_lahir   date         not null,
    poli_kode       varchar(3)   not null references poli (kode),
    jadwal_id       bigint       references jadwal_dokter (id),
    tanggal         date         not null,
    keluhan         varchar(500) not null,
    penjamin        varchar(10)  not null
                    check (penjamin in ('TUNAI', 'BPJS', 'ASURANSI')),
    nomor_polis     varchar(30),
    status          varchar(20)  not null
                    check (status in ('MENUNGGU_KONFIRMASI', 'DIKONFIRMASI', 'DITOLAK')),
    alasan_tolak    varchar(255),
    slot_pending    bigint       not null,
    antrean_id      bigint       unique references antrean (id),
    dibuat_pada     timestamp    not null,
    ditangani_pada  timestamp,
    ditangani_oleh  varchar(50)
);

create unique index idx_pendaftaran_pending
    on pendaftaran_online (nik, poli_kode, tanggal, slot_pending);
create index idx_pendaftaran_status on pendaftaran_online (status, tanggal);

alter table kunjungan add column penjamin varchar(10);
alter table kunjungan add column nomor_polis varchar(30);
```

- [ ] **Step 4: Tulis entitas `PendaftaranOnline`**

Getter/setter sesuai Interfaces; `slotPending` diperbarui di satu tempat:

```java
public void ubahStatus(Status baru) {
    this.status = baru;
    this.slotPending = baru == Status.MENUNGGU_KONFIRMASI ? 0L : id;
    this.ditanganiPada = LocalDateTime.now();
}
public void konfirmasi(Antrean a, String oleh) { this.antrean = a; this.ditanganiOleh = oleh; ubahStatus(Status.DIKONFIRMASI); }
public void tolak(String alasan, String oleh) { this.alasanTolak = alasan; this.ditanganiOleh = oleh; ubahStatus(Status.DITOLAK); }
```

`@ManyToOne` untuk `poli` dan `jadwal`, `@OneToOne @JoinColumn(name="antrean_id")` untuk antrean (boleh null). Field PII (`nik`, `noBpjs`, `noHp`) memakai aksesor biasa — penyamaran dilakukan DTO/resource publik (Task 6), bukan entitas.

- [ ] **Step 5: Tambah kolom penjamin di `Kunjungan`**

```java
@Enumerated(EnumType.STRING) @Column(length = 10)
private PendaftaranOnline.Penjamin penjamin;
@Column(name = "nomor_polis", length = 30)
private String nomorPolis;
```
Tambahkan getter/setter. Konstruktor `Kunjungan(Antrean)` tidak berubah.

- [ ] **Step 6: Jalankan tes, pastikan lulus**

Run: `mvn -q test -Dtest=MigrasiTest`
Expected: PASS semua, termasuk tes baru.

- [ ] **Step 7: Commit**

```bash
git add src/main/resources/db/migration/V6__pendaftaran_online_dan_penjamin.sql src/main/java/id/portofolio/simrs/entity/PendaftaranOnline.java src/main/java/id/portofolio/simrs/entity/Kunjungan.java src/test/java/id/portofolio/simrs/MigrasiTest.java
git commit -m "feat: skema pendaftaran online dan penjamin di kunjungan"
```

---

### Task 2: Master mengikuti situs (seed 18 poli, dokter, jadwal)

**Files:**
- Modify: `src/main/java/id/portofolio/simrs/service/Migrasi.java` (metode `isiPoliBilaKosong`)
- Modify: `src/main/java/id/portofolio/simrs/service/JadwalService.java` (`isiAwal`)
- Test: `src/test/java/id/portofolio/simrs/ApiIntegrationTest.java` (jumlah poli)

**Interfaces:**
- Consumes: `Poli(String kode, String nama, int kuotaHarian)`, `Dokter(String kode, String nama, String spesialisasi, String sip)`, `JadwalDokter(Dokter, Poli, DayOfWeek, LocalTime, LocalTime, int kuota)`.
- Produces: data seed 18 poli; dokter & jadwal fiktif tambahan; sesi uji lama dipertahankan (`INT` Senin 08.00–12.00 kuota 15, `ANA` Senin 13.00–15.00 kuota 2, `GIG` Rabu 09.00–12.00 kuota 10, `INT` Jumat 08.00–11.00 kuota 10).

- [ ] **Step 1: Ubah tes jumlah poli yang gagal**

`ApiIntegrationTest.daftarPoli`: `assertEquals(5, …)` → `assertEquals(18, …)`.

- [ ] **Step 2: Jalankan tes, pastikan gagal**

Run: `mvn -q test -Dtest=ApiIntegrationTest#daftarPoli`
Expected: FAIL — actual 5.

- [ ] **Step 3: Tambah 13 poli di `Migrasi.isiPoliBilaKosong`**

Setelah lima `persist` yang ada, tambah dengan kuota harian:

| Kode | Nama | Kuota |
|---|---|---|
| `KIA` | Klinik KIA | 30 |
| `ORT` | Spesialis Ortopedi dan Traumatologi | 25 |
| `LAK` | Klinik Laktasi | 20 |
| `PAR` | Spesialis Paru | 25 |
| `BED` | Spesialis Bedah | 25 |
| `VAK` | Klinik Vaksin | 40 |
| `BMI` | Spesialis Bedah Mulut | 20 |
| `KGJ` | Spesialis Konservasi Gigi | 20 |
| `JAN` | Spesialis Jantung dan Pembuluh Darah | 25 |
| `MTA` | Spesialis Mata | 25 |
| `PSI` | Psikolog Klinis | 20 |
| `SAR` | Spesialis Saraf | 25 |
| `THT` | Spesialis THT | 25 |

- [ ] **Step 4: Tambah dokter & jadwal fiktif di `JadwalService.isiAwal`**

Setelah blok seed lama, tambah ~12 dokter fiktif (kode `D004`–`D015`) satu per poli baru, dengan pola jam meniru situs (pagi 07.00–12.00, siang 13.00–18.00, malam 18.00–21.00, Sabtu/Minggu). **Wajib** menyertakan minimal satu sesi non-Senin (mis. `PAR` Selasa 15.00–17.00) karena `JadwalDokterTest` membutuhkannya, dan **tidak boleh** ada sesi Senin berkuota ≤ 2 selain `ANA` (agar pemilihan sesi uji tetap deterministik).

- [ ] **Step 5: Jalankan tes, pastikan lulus**

Run: `mvn -q test -Dtest=ApiIntegrationTest,RingkasanQueryTest,JadwalDokterTest`
Expected: PASS (JadwalDokterTest masih memakai indeks dan akan dirapikan di Task 3; bila gagal, catat dan lanjut ke Task 3).

- [ ] **Step 6: Commit**

```bash
git add src/main/java/id/portofolio/simrs/service/Migrasi.java src/main/java/id/portofolio/simrs/service/JadwalService.java src/test/java/id/portofolio/simrs/ApiIntegrationTest.java
git commit -m "feat: master 18 poli dan jadwal dokter mengikuti struktur situs"
```

---

### Task 3: Jadwal per dokter + CRUD master (ADMIN)

**Files:**
- Modify: `src/main/java/id/portofolio/simrs/service/JadwalService.java`
- Modify: `src/main/java/id/portofolio/simrs/service/AntreanService.java` (tulis poli)
- Modify: `src/main/java/id/portofolio/simrs/resource/JadwalResource.java`
- Modify: `src/main/java/id/portofolio/simrs/resource/PoliResource.java`
- Create: `src/main/java/id/portofolio/simrs/dto/MasterRequest.java`
- Test: `src/test/java/id/portofolio/simrs/MasterAdminTest.java`
- Test (rapikan): `src/test/java/id/portofolio/simrs/JadwalDokterTest.java`

**Interfaces:**
- Consumes: `AuditService.catat(em, aktor, Aksi, entitas, kunci, keterangan)`.
- Produces:
  - `JadwalService.jadwalDokter(String kodeDokter): List<JadwalDokter>` — semua sesi dokter, urut hari enum + jam.
  - `JadwalService.dokterWajib(String kode): Dokter` (404).
  - `JadwalService.tambahDokter(MasterDokterRequest): Dokter`; `ubahDokter(String kode, MasterDokterRequest)`; `nonaktifkanDokter(String kode)`.
  - `JadwalService.tambahJadwal(...)`, `ubahJadwal(Long id, ...)`, `hapusJadwal(Long id)` (409 bila direferensikan antrean atau permintaan tertunda).
  - `AntreanService.semuaPoli()`, `tambahPoli(...)`, `ubahPoli(String kode, ...)`, `hapusPoli(String kode)` (409 bila direferensikan `jadwal_dokter`, `antrean`, atau `pendaftaran_online` tertunda).
  - `record MasterDokterRequest(String kodeDokter, String nama, String spesialisasi, String noSip, Boolean aktif)`, `record MasterJadwalRequest(Long dokterId, String poliKode, DayOfWeek hari, LocalTime jamMulai, LocalTime jamSelesai, int kuota)`, `record MasterPoliRequest(String nama, int kuotaHarian)` di `dto/MasterRequest.java` dengan anotasi `@NotBlank/@NotNull/@Positive`.

- [ ] **Step 1: Tulis tes `MasterAdminTest` yang gagal**

Pola `JadwalDokterTest` (server sendiri, port `18091`). Kasus:

```java
// 1. GET /dokter/{kode}/jadwal -> 200, berisi 1..7 entri, punya field hari, jam, kuota, poli
// 2. ADMIN POST /dokter -> 201; DOKTER/PENDAFTARAN POST -> 403
// 3. ADMIN POST /jadwal memakai dokter baru + poli baru -> 201; GET /jadwal?tanggal= hari itu memuatnya
// 4. ADMIN DELETE /jadwal/{id} yang sudah dipakai antrean -> 409 dengan pesan berisi "antrean"
// 5. ADMIN DELETE /dokter/{kode} -> 200; GET /dokter tidak lagi memuatnya; nama tetap terlihat di antrean lama
// 6. ADMIN POST /poli kode ZZZ -> 201; DELETE /poli/ZZZ -> 200
// 7. ADMIN DELETE /poli/UMU -> 409 (dipakai antrean/jadwal)
```

- [ ] **Step 2: Jalankan tes, pastikan gagal**

Run: `mvn -q test -Dtest=MasterAdminTest`
Expected: FAIL — endpoint 404/405.

- [ ] **Step 3: Implementasi endpoint master**

`JadwalResource`:
- `GET /dokter/{kode}` → `ApiResponse.ok(dokter)`.
- `GET /dokter/{kode}/jadwal` → `ApiResponse.ok(service.jadwalDokter(kode))`.
- `POST /dokter`, `PUT /dokter/{kode}` (ADMIN) → 201/200.
- `DELETE /dokter/{kode}` (ADMIN) → nonaktifkan, `ApiResponse.ok(null)`.
- `POST /jadwal`, `PUT /jadwal/{id}`, `DELETE /jadwal/{id}` (ADMIN).

`PoliResource`: `POST /poli`, `PUT /poli/{kode}`, `DELETE /poli/{kode}` (ADMIN).

Semua memeriksa referensi sebelum hapus dengan query `count`; pesan 409 menyebut entitas yang menahan ("Masih dipakai ... antrean"). Audit memakai `AuditService.catat(em, aktor, …)` di transaksi yang sama.

`hapusJadwal` juga menolak bila ada `pendaftaran_online` berstatus `MENUNGGU_KONFIRMASI` dengan `jadwal_id` itu.

- [ ] **Step 4: Rapikan `JadwalDokterTest` agar tidak bergantung indeks**

Ganti pemilihan `response[0]` dan "kuota ≤ 2 di Senin" menjadi pencarian by-kriteria: cari sesi `poli.kode == "INT"` dan `hari == "SENIN"`; cari sesi Senin dengan `kuota <= 2` (harus `ANA`); cari satu sesi dengan `hari != "SENIN"`. Assertion perilaku tidak berubah.

- [ ] **Step 5: Jalankan tes, pastikan lulus**

Run: `mvn -q test -Dtest=MasterAdminTest,JadwalDokterTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add src/main/java/id/portofolio/simrs/service/JadwalService.java src/main/java/id/portofolio/simrs/service/AntreanService.java src/main/java/id/portofolio/simrs/resource/JadwalResource.java src/main/java/id/portofolio/simrs/resource/PoliResource.java src/main/java/id/portofolio/simrs/dto/MasterRequest.java src/test/java/id/portofolio/simrs/MasterAdminTest.java src/test/java/id/portofolio/simrs/JadwalDokterTest.java
git commit -m "feat: CRUD master dan jadwal per dokter"
```

---

### Task 4: Varian transaksi `ambilNomor(em, …)` dan `tambahDalamTransaksi(em, …)`

**Files:**
- Modify: `src/main/java/id/portofolio/simrs/service/AntreanService.java`
- Modify: `src/main/java/id/portofolio/simrs/service/PasienService.java`
- Test: seluruh tes lama (regresi) + `src/test/java/id/portofolio/simrs/AntreanKonkurenTest.java`

**Interfaces:**
- Consumes: —
- Produces:
  - `AntreanService.ambilNomor(EntityManager em, AntreanRequest req): Antrean` — logika yang sama, tanpa membuka transaksi; `ambilNomor(AntreanRequest)` lama menjadi pembungkus `db.tx(em -> ambilNomor(em, req))`.
  - `PasienService.tambahDalamTransaksi(EntityManager em, PasienRequest req): Pasien` — logika `tambah` tanpa `db.tx`; `tambah` lama membungkusnya.
  - `PasienService.cariBerdasarkanNik(em, nik): Optional<Pasien>` dan `cariBerdasarkanBpjs(em, bpjs): Optional<Pasien>`.

- [ ] **Step 1: Refaktor tanpa mengubah perilaku**

Pindahkan badan `ambilNomor` dan `tambah` ke varian `(em, …)`. Pemanggil lama tetap memakai varian transaksi-luar. Jangan mengubah urutan cek atau pesan.

- [ ] **Step 2: Jalankan seluruh tes**

Run: `mvn -q test`
Expected: PASS — 95+ tes hijau (bukti refaktor tidak mengubah perilaku).

- [ ] **Step 3: Commit**

```bash
git add src/main/java/id/portofolio/simrs/service/AntreanService.java src/main/java/id/portofolio/simrs/service/PasienService.java
git commit -m "refactor: varian transaksi-luar untuk ambilNomor dan tambah pasien"
```

---

### Task 5: Service pendaftaran online — submit, cek, daftar

**Files:**
- Create: `src/main/java/id/portofolio/simrs/dto/PendaftaranOnlineRequest.java`
- Create: `src/main/java/id/portofolio/simrs/service/PendaftaranOnlineService.java`
- Test: `src/test/java/id/portofolio/simrs/PendaftaranOnlineTest.java` (bagian submit/cek)

**Interfaces:**
- Consumes: `Pasien.JenisKelamin`, `PendaftaranOnline.Penjamin`, `Poli`, `JadwalDokter`.
- Produces:
  - `record PendaftaranOnlineRequest(String nama, String nik, String noBpjs, String noHp, Pasien.JenisKelamin jenisKelamin, LocalDate tanggalLahir, String kodePoli, Long jadwalId, LocalDate tanggal, String keluhan, PendaftaranOnline.Penjamin penjamin, String nomorPolis)`.
  - `record PendaftaranPublikView(String kode, String status, String poli, String dokter, String tanggal, String jam, String nama, String nik, String noBpjs, String noHp, String nomorAntrean, String alasanTolak)` — **semua PII sudah tersamar**.
  - `PendaftaranOnlineService.ajukan(PendaftaranOnlineRequest): PendaftaranOnline`
  - `PendaftaranOnlineService.lihatPublik(String kode): PendaftaranPublikView` (404 bila tak ada)
  - `PendaftaranOnlineService.daftar(Status, LocalDate): List<PendaftaranOnline>`
  - `record OpsiJadwal(String kodePoli, String namaPoli, String kodeDokter, String namaDokter, Long jadwalId, String hari, String jam, int kuota)` — **tanpa SIP/data internal**; `PendaftaranOnlineService.opsi(): List<OpsiJadwal>` untuk tujuh hari ke depan (dihitung dari `JadwalService.daftar`).

- [ ] **Step 1: Tulis tes submit/cek yang gagal**

`PendaftaranOnlineTest` (port `18092`, pola tes ada). Kasus:

```java
// submit valid, tanpa header apa pun -> 201, kode berawalan "ONL-", status MENUNGGU_KONFIRMASI
// submit NIK sama + poli + tanggal sama -> 409 (pesan "sudah ada permintaan")
// submit tanggal kemarin -> 400 (pesan "7 hari")
// submit tanggal 8 hari ke depan -> 400
// submit penjamin BPJS tanpa noBpjs -> 400 (pesan "BPJS")
// submit penjamin ASURANSI tanpa nomorPolis -> 400 (pesan "polis")
// submit jadwalId yang bukan milik poli -> 400
// submit jadwal yang tidak berlaku di tanggal itu -> 400
// GET /pendaftaran-online/{kode} tanpa kredensial -> 200; nik/noBpjs/noHp tersamar ("*")
// GET /pendaftaran-online/{kode-acak} -> 404
// GET /pendaftaran-online (tanpa kode) tanpa kredensial -> 401
// GET /pendaftaran-online?status=MENUNGGU_KONFIRMASI dengan login pendaftaran -> 200 memuat kode itu
```

- [ ] **Step 2: Jalankan tes, pastikan gagal**

Run: `mvn -q test -Dtest=PendaftaranOnlineTest`
Expected: FAIL — endpoint belum ada.

- [ ] **Step 3: Implementasi validasi & submit**

`ajukan` dalam `db.tx`:
1. Validasi bean + aturan bisnis: `tanggal` ≥ hari ini dan ≤ hari ini+7; poli ada; jadwal (bila ada) milik poli dan `berlakuPada(tanggal)`; `penjamin==BPJS` ⇒ `noBpjs` wajib; `penjamin==ASURANSI` ⇒ `nomorPolis` wajib.
2. Kode: `"ONL-" + tanggalDibuat.format("yyMMdd") + "-" + 4 char acak` dari `UUID.randomUUID().toString().replace("-","").substring(0,4).toUpperCase()`; retry sekali bila bentrok (kode unik).
3. `slotPending=0`; insert. Pelanggaran unique index `(nik, poli, tanggal, slot_pending)` → `ApiException.conflict("Sudah ada permintaan daftar online ...")`.
4. `AuditService.catat(em, "publik", Aksi.CREATE, "pendaftaran_online", kode, "Permintaan daftar online")` — tanpa NIK/BPJS.

`lihatPublik` membangun `PendaftaranPublikView` dengan penyamaran: NIK tampak 4 depan, BPJS tampak 4 depan + `*`, HP tampak 3 depan + `*`.

- [ ] **Step 4: Jalankan tes, pastikan lulus**

Run: `mvn -q test -Dtest=PendaftaranOnlineTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/id/portofolio/simrs/dto/PendaftaranOnlineRequest.java src/main/java/id/portofolio/simrs/service/PendaftaranOnlineService.java src/test/java/id/portofolio/simrs/PendaftaranOnlineTest.java
git commit -m "feat: ajukan dan cek pendaftaran online"
```

---

### Task 6: Konfirmasi/tolak + resource publik + AuthFilter pola

**Files:**
- Modify: `src/main/java/id/portofolio/simrs/service/PendaftaranOnlineService.java`
- Create: `src/main/java/id/portofolio/simrs/dto/KonfirmasiPendaftaranRequest.java`, `src/main/java/id/portofolio/simrs/dto/TolakPendaftaranRequest.java`
- Create: `src/main/java/id/portofolio/simrs/resource/PendaftaranOnlineResource.java`
- Modify: `src/main/java/id/portofolio/simrs/config/AuthFilter.java`
- Modify: `src/main/java/id/portofolio/simrs/config/AppConfig.java`
- Test: `src/test/java/id/portofolio/simrs/PendaftaranOnlineTest.java` (bagian konfirmasi)

**Interfaces:**
- Consumes: `AntreanService.ambilNomor(em, req)`, `PasienService.tambahDalamTransaksi(em, req)`, `PasienService.cariBerdasarkanNik/Bpjs`.
- Produces:
  - `record KonfirmasiPendaftaranRequest(String noRm)` (boleh null).
  - `record TolakPendaftaranRequest(@NotBlank String alasan)`.
  - `PendaftaranOnlineService.konfirmasi(String kode, String noRm, String aktor): Antrean`
  - `PendaftaranOnlineService.tolak(String kode, String alasan, String aktor): PendaftaranOnline`

- [ ] **Step 1: Tulis tes konfirmasi yang gagal**

```java
// konfirmasi oleh pendaftaran -> 201, body antrean; pendaftaran_online.status DIKONFIRMASI
// konfirmasi ulang -> 200, kodeBooking sama (bukan 409, bukan antrean kedua; hitung antrean pasien tetap 1)
// konfirmasi NIK yang sudah terdaftar -> pasien lama dipakai (jumlah pasien tidak bertambah)
// konfirmasi dengan noRm milik pasien yang NIK/BPJS-nya beda -> 409
// permintaan NIK pasien A + BPJS pasien B -> 409
// konfirmasi saat kuota sesi penuh -> 409, permintaan tetap MENUNGGU_KONFIRMASI
// konfirmasi permintaan bertanggal lampau (disuntik lewat repository) -> 409
// konfirmasi oleh DOKTER -> 403
// tolak -> 200, status DITOLAK, alasan tersimpan; konfirmasi setelah tolak -> 409
// kunjungan hasil konfirmasi penjamin ASURANSI mencatat penjamin + nomorPolis (buka via DILAYANI)
// antrean JKN biasa membuka kunjungan dengan penjamin BPJS
```

- [ ] **Step 2: Jalankan tes, pastikan gagal**

Run: `mvn -q test -Dtest=PendaftaranOnlineTest`
Expected: FAIL.

- [ ] **Step 3: Implementasi `konfirmasi`**

Dalam satu `db.tx`:
1. Muat permintaan dengan `LockModeType.PESSIMISTIC_WRITE` lewat `find`. 404 bila tak ada.
2. `DITOLAK` → 409; `DIKONFIRMASI` → kembalikan `getAntrean()` (replay, resource membalas 200).
3. `tanggal.isBefore(LocalDate.now())` → 409 ("tanggal kunjungan sudah lewat").
4. Pilih/buat pasien: bila `noRm` ada → `PasienService.cariWajib`; NIK/BPJS-nya wajib sama dengan permintaan (selain itu 409). Bila tidak ada `noRm` → cocokkan NIK; bila tak ada, cocokkan BPJS; bila NIK milik pasien A dan BPJS milik pasien B → 409. Bila tidak cocok sama sekali → `PasienService.tambahDalamTransaksi(em, new PasienRequest(...))`.
5. Penjamin BPJS tapi pasien tanpa BPJS → 409 ("lengkapi nomor BPJS pasien").
6. `AntreanService.ambilNomor(em, new AntreanRequest(noRm, poliKode, tanggal, jenis, jadwalId))`; `jenis = penjamin==BPJS ? "JKN" : "UMUM"`.
7. `p.konfirmasi(antrean, aktor)`; audit statik. Semua gagal = rollback utuh (permintaan tetap tertunda).

`tolak`: lock, hanya dari `MENUNGGU_KONFIRMASI` (selain itu 409), simpan alasan + aktor, audit.

- [ ] **Step 4: Implementasi `PendaftaranOnlineResource`**

- `@Path("/pendaftaran-online")`, `@Consumes/@Produces(JSON)`.
- `POST` (publik) → 201 `ApiResponse.created(pendaftaranPublikView)`.
- `GET /opsi` (publik) → `ApiResponse.ok(List<OpsiJadwal>)`.
- `GET /{kode}` (publik) → `ApiResponse.ok(lihatPublik(kode))`.
- `GET` tanpa segmen (PENDAFTARAN, ADMIN) → daftar.
- `POST /{kode}/konfirmasi` (PENDAFTARAN, ADMIN) → bila sudah `DIKONFIRMASI` → 200, selain itu 201.
- `POST /{kode}/tolak` (PENDAFTARAN, ADMIN) → 200.

- [ ] **Step 5: Perluas `AuthFilter` dengan aturan publik (method, pola)**

```java
private static boolean publikMethodPath(String method, String path) {
    if ("POST".equals(method)) return path.equals("pendaftaran-online");
    if (!"GET".equals(method)) return false;
    return path.equals("pendaftaran-online/opsi")
        || (path.startsWith("pendaftaran-online/") && path.indexOf('/', "pendaftaran-online/".length()) < 0);
}
```
Panggil sebelum cek `PUBLIK`. Tambah tes regresi di `PendaftaranOnlineTest`: `GET /pasien`, `GET /antrean`, `GET /pendaftaran-online` tetap 401.

- [ ] **Step 6: Daftarkan resource & service di `AppConfig` + `OpenApiConfig`**

`packages("...resource")` sudah memindai; tambah `PendaftaranOnlineService` di binder dan `PendaftaranOnlineResource.class` di daftar `OpenApiConfig`.

- [ ] **Step 7: Snapshot penjamin di `KunjunganService.bukaBilaBelum`**

Saat membuat `Kunjungan`: bila `antrean.getJadwal()` tidak cukup, cari permintaan dengan `antrean_id = a.id` (query di `PendaftaranOnlineService.cariUntukAntrean(em, a)`), salin `penjamin`/`nomorPolis`; bila tidak ada, turunkan `JKN→BPJS`, `UMUM→TUNAI`.

- [ ] **Step 8: Jalankan tes, pastikan lulus**

Run: `mvn -q test -Dtest=PendaftaranOnlineTest`
Expected: PASS.

- [ ] **Step 9: Commit**

```bash
git add src/main/java/id/portofolio/simrs/service/PendaftaranOnlineService.java src/main/java/id/portofolio/simrs/dto/KonfirmasiPendaftaranRequest.java src/main/java/id/portofolio/simrs/dto/TolakPendaftaranRequest.java src/main/java/id/portofolio/simrs/resource/PendaftaranOnlineResource.java src/main/java/id/portofolio/simrs/config/AuthFilter.java src/main/java/id/portofolio/simrs/config/AppConfig.java src/main/java/id/portofolio/simrs/config/OpenApiConfig.java src/main/java/id/portofolio/simrs/service/KunjunganService.java src/test/java/id/portofolio/simrs/PendaftaranOnlineTest.java
git commit -m "feat: konfirmasi/tolak pendaftaran online dan penjamin kunjungan"
```

---

### Task 7: Tagihan menampilkan penjamin

**Files:**
- Modify: `src/main/java/id/portofolio/simrs/entity/Tagihan.java`
- Test: `src/test/java/id/portofolio/simrs/TagihanTest.java`

**Interfaces:**
- Produces: `Tagihan.getPenjamin(): PendaftaranOnline.Penjamin` dan `Tagihan.getNomorPolis(): String` — diturunkan dari `kunjungan` (`@Transient`), null bila belum diisi.

- [ ] **Step 1: Tulis tes yang gagal**

Di `TagihanTest`, setelah kunjungan dibuka dari antrean JKN, `GET .../tagihan` memuat `penjamin == "BPJS"`; setelah konfirmasi online ASURANSI memuat `"ASURANSI"` + nomor polis.

- [ ] **Step 2: Jalankan tes, pastikan gagal**

Run: `mvn -q test -Dtest=TagihanTest`
Expected: FAIL — field tidak ada.

- [ ] **Step 3: Tambah aksesor `@Transient` di `Tagihan`**

```java
@Transient public PendaftaranOnline.Penjamin getPenjamin() { return kunjungan.getPenjamin(); }
@Transient public String getNomorPolis() { return kunjungan.getNomorPolis(); }
```

- [ ] **Step 4: Jalankan tes, pastikan lulus**

Run: `mvn -q test -Dtest=TagihanTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src/main/java/id/portofolio/simrs/entity/Tagihan.java src/test/java/id/portofolio/simrs/TagihanTest.java
git commit -m "feat: tagihan menampilkan penjamin kunjungan"
```

---

### Task 8: UI demo — mode publik, panel petugas, jadwal dokter

**Files:**
- Modify: `src/main/resources/web/index.html`
- Test: `src/test/java/id/portofolio/simrs/DemoDanDokumentasiTest.java`

**Interfaces:**
- Consumes: `POST /pendaftaran-online`, `GET /pendaftaran-online/opsi`, `GET /pendaftaran-online/{kode}`, `GET /pendaftaran-online?status=`, `POST /{kode}/konfirmasi`, `POST /{kode}/tolak`, `GET /dokter`, `GET /dokter/{kode}/jadwal`.

- [ ] **Step 1: Tulis tes penanda UI yang gagal**

Di `DemoDanDokumentasiTest`: `GET /` memuat teks `Daftar Online`, `Jadwal Dokter`, `Permintaan Daftar Online`; `GET /api/openapi.json` memuat path `pendaftaran-online`.

- [ ] **Step 2: Jalankan tes, pastikan gagal**

Run: `mvn -q test -Dtest=DemoDanDokumentasiTest`
Expected: FAIL.

- [ ] **Step 3: Bangun mode publik**

Tambahkan tombol/link "Daftar Online" di header yang membuka `<dialog id="daftarOnline">` (isian poli → sesi dari `/pendaftaran-online/opsi`, tanggal, data diri, keluhan, penjamin + nomor polis). Kirim `POST` **tanpa** header Authorization; tampilkan kode + status; sediakan input "Cek kode" memanggil `GET /{kode}`. Form ini tetap bisa dipakai walau belum login.

- [ ] **Step 4: Bangun panel petugas + jadwal dokter**

- Kolom kiri: `<section id="seksiJadwal">Jadwal Dokter</section>` — pilih dokter (`GET /dokter`), tampilkan tabel Senin–Minggu dari `GET /dokter/{kode}/jadwal`.
- Kolom kanan: `<section id="seksiPermintaan">Permintaan Daftar Online</section>` — tampil hanya bila `boleh('ADMIN','PENDAFTARAN')`; muat `GET /pendaftaran-online?status=MENUNGGU_KONFIRMASI`; tombol Konfirmasi (menampilkan pasien yang cocok dari respons server setelah konfirmasi; bila 409, tampilkan `metadata.message`) dan Tolak (dialog kecil alasan).
- Dialog detail Tagihan: tambah baris "Penjamin: {penjamin} {nomorPolis}".

- [ ] **Step 5: Jalankan tes, pastikan lulus**

Run: `mvn -q test -Dtest=DemoDanDokumentasiTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add src/main/resources/web/index.html src/test/java/id/portofolio/simrs/DemoDanDokumentasiTest.java
git commit -m "feat: UI daftar online publik, panel petugas, dan jadwal dokter"
```

---

### Task 9: Dokumentasi, skrip demo, dan regresi penuh

**Files:**
- Modify: `README.md`
- Modify: `demo.ps1`
- Modify: `src/main/resources/web/index.html` (tautan/teks bila perlu)

**Interfaces:**
- Consumes: semua endpoint Task 1–8.

- [ ] **Step 1: Perbarui `demo.ps1`**

Setelah alur lama, tambah: `POST /pendaftaran-online` (tanpa token) → ambil kode → login `pendaftaran` → `POST /{kode}/konfirmasi` → tampilkan nomor antrean. Setiap kegagalan mencetak `metadata.message` dan berhenti dengan exit code bukan nol.

- [ ] **Step 2: Perbarui `README.md`**

- Fitur: daftar 18 poli, jadwal per dokter, pendaftaran online, penjamin.
- Tabel endpoint baru (publik vs petugas) + kolom akses.
- Catatan eksplisit: nama dokter fiktif mengikuti struktur situs RSU Unmuh Jember; endpoint publik hanya untuk demo, **tanpa rate limiting**, jangan pakai data pasien nyata.
- "Pengembangan berikutnya": tambah rate limiting & antispam untuk pendaftaran publik.

- [ ] **Step 3: Jalankan seluruh tes**

Run: `mvn -q test`
Expected: PASS — semua tes hijau (95 lama + baru).

- [ ] **Step 4: Uji JAR**

Run: `mvn -q package && java -jar target/mini-simrs-api.jar` (hentikan setelah log start), lalu `curl -s http://localhost:8080/api/openapi.json | grep -c pendaftaran-online` (≥1).
Expected: aplikasi start, spesifikasi memuat path baru.

- [ ] **Step 5: Commit**

```bash
git add README.md demo.ps1 src/main/resources/web/index.html
git commit -m "docs: dokumentasi dan demo pendaftaran online Tahap 1"
```

---

## Self-Review

- **Spec coverage:** master 18 poli (Task 2), CRUD + jadwal per dokter (Task 3), pendaftaran online submit/cek (Task 5), konfirmasi/tolak + AuthFilter + penjamin snapshot (Task 6), penjamin di tagihan (Task 7), UI (Task 8), dokumentasi/demo (Task 9), migrasi (Task 1), varian transaksi (Task 4). Semua bagian spec punya task.
- **Review Focus:** (1) konfirmasi ganda → Task 6 tes replay; (2) tanggal lampau → Task 6 tes 409; (3) NIK/BPJS beda pasien → Task 6 tes 409; (4) hapus master dipakai → Task 3 tes 409; (5) endpoint publik bocor → Task 6 tes 401 + tersamar. Terpenuhi.
- **Type consistency:** `ambilNomor(em, req)`, `tambahDalamTransaksi(em, req)`, `PendaftaranOnline.Penjamin`, `PendaftaranPublikView`, `OpsiJadwal`, `MasterDokterRequest`, `slotPending` dipakai konsisten antar-task.
- **Proportion:** rencana memuat tanda tangan & assertion, bukan badan kode; algoritma asing (slot pending, pencocokan pasien) dijelaskan singkat.
- **Catatan keputusan:** arah relasi dipilih `pendaftaran_online.antrean_id` (bukan di `antrean`) untuk menghindari FK melingkar; spec sudah disesuaikan.
