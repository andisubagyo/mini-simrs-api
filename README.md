# Mini SIMRS REST API

REST API sederhana untuk **pendaftaran pasien, antrean poli, dan pelayanan rawat jalan** rumah sakit.
Konsepnya meniru alur di SIMRS dan **Antrean Online BPJS (Mobile JKN)**: ada nomor rekam medis, kode booking, nomor antrean, kuota poli, status antrean, jadwal dokter, catatan kunjungan, resep, dan tagihan.

Dibangun dengan teknologi **Java EE / Jakarta EE**:

| Teknologi | Fungsi di proyek |
|---|---|
| **Jakarta REST (JAX-RS)** (Jersey 3) | Endpoint REST API |
| **Jakarta Persistence (JPA)** (Hibernate 6) | Akses database (ORM) |
| **Jakarta Bean Validation** | Validasi input (NIK 16 digit, BPJS 13 digit, dll.) |
| **Jakarta Dependency Injection** (HK2) | Injeksi service ke resource |
| **Grizzly** | HTTP server embedded (bisa jalan tanpa install app server) |
| **Flyway** | Migrasi skema database (V1–V5) |
| **H2 / MySQL / PostgreSQL** | Database |
| **JUnit 5** | Pengujian end-to-end lewat HTTP |

## Fitur

- **Pasien**: CRUD dan pencarian (nama/NIK/no BPJS), nomor RM otomatis (`RM-000001`), tolak NIK/BPJS ganda.
- **Antrean**: ambil nomor (`INT-001`) dan kode booking (`20261208INT001`), dengan aturan:
  - satu pasien hanya satu antrean aktif per poli per hari (antrean batal boleh diulang),
  - tidak boleh melebihi kuota harian poli,
  - pasien JKN wajib punya nomor BPJS,
  - nomor antrean aman dari pendaftaran bersamaan (*pessimistic lock*).
- **Alur status antrean** yang terkontrol: `MENUNGGU → DIPANGGIL → DILAYANI → SELESAI` (atau `BATAL`), tidak bisa loncat.
- **Ringkasan dashboard** per poli: total, sisa kuota, menunggu, dilayani, selesai, nomor terakhir dipanggil.
- **Jadwal dokter**: dokter praktik per poli pada hari & jam tertentu, dengan kuota per sesi. Antrean wajib memilih sesi (`jadwalId`) untuk poli yang punya jadwal.
- **18 poli & jadwal per dokter**: struktur poli/klinik mengikuti situs RSU Unmuh Jember (Klinik KIA, Ortopedi, Paru, Bedah, Vaksin, Jantung, Mata, Saraf, THT, dst.). Jadwal tiap dokter tersedia di `GET /dokter/{kode}/jadwal`. **Nama dokter dan datanya fiktif**; hanya struktur poli dan pola jam yang meniru situs.
- **Master (ADMIN)**: tambah/ubah/nonaktifkan dokter, tambah/ubah/hapus jadwal, tambah/ubah/hapus poli. Data yang masih dipakai (antrean, jadwal, permintaan online) ditolak dengan `409`, bukan error server.
- **Pendaftaran online**: pasien mengajukan kunjungan **tanpa login** (7 hari ke depan), petugas mengonfirmasi (menjadi antrean lewat aturan kuota yang sama) atau menolak dengan alasan. Satu permintaan tertunda per NIK + poli + tanggal; konfirmasi ganda mengembalikan antrean yang sama.
- **Penjamin pembayaran**: TUNAI / BPJS / ASURANSI tercatat di kunjungan (dari permintaan online, atau diturunkan dari jenis pasien JKN → BPJS, UMUM → TUNAI) dan tampil di tagihan.
- **Kunjungan (encounter)**: terbuka otomatis saat antrean `DILAYANI`, ditutup dengan keluhan, diagnosis ICD-10, dan catatan. Kunjungan selesai menutup antrean. Riwayat per pasien tersedia.
- **Resep**: baris obat menempel pada kunjungan; hanya bisa ditambah selama kunjungan berlangsung.
- **Tagihan**: baris biaya per kunjungan (konsultasi/obat/tindakan/administrasi), total otomatis, pelunasan sekali lalu terkunci.
- **Keamanan**:
  - **Login petugas (JWT)** dengan peran `ADMIN`, `PENDAFTARAN`, `DOKTER`, `PERAWAT`, `MANAJEMEN`.
  - **API key** (`X-Api-Key`) tetap berlaku untuk integrasi mesin-ke-mesin.
  - **RBAC** per endpoint via anotasi `@BolehDiaksesOleh`.
  - **PII disamarkan** (NIK/BPJS) untuk peran yang tidak membutuhkannya (UU PDP 27/2022).
- **Audit trail**: setiap perubahan data penting dicatat (aktor, aksi, entitas, waktu) — `GET /audit` untuk admin.
- **Idempotensi**: header `Idempotency-Key` mencegah pendaftaran ganda saat tombol/retry terkirim dua kali.
- **Observability**: setiap respons membawa `X-Request-Id`; satu baris log akses per permintaan.
- **Format respons seragam** ala web service BPJS:

```json
{ "metadata": { "code": 200, "message": "OK" }, "response": { ... } }
```

## Cara menjalankan

Kebutuhan: **JDK 17+** dan **Maven 3.8+**.

```bash
mvn test            # jalankan seluruh skenario pengujian (end-to-end, H2 in-memory)
mvn exec:java       # jalankan server di http://localhost:8080
```

Atau buat file JAR mandiri:

```bash
mvn package
java -jar target/mini-simrs-api.jar
```

### Demo

- **Halaman web**: buka http://localhost:8080/ — masuk dengan akun demo, lalu daftarkan pasien, pilih sesi dokter, ambil nomor antrean, ubah status, dan isi catatan klinis. Klik **Detail** pada baris antrean untuk membuka **Kunjungan/Klinis**, **Resep**, **Tagihan**, dan **FHIR**; bagian **Riwayat Pasien** menampilkan kunjungan sebelumnya. Tombol **Daftar Online** di header membuka form pendaftaran publik (tanpa login, bisa dicek lewat kode); petugas pendaftaran melihat panel **Permintaan Daftar Online** untuk konfirmasi/tolak, dan panel **Jadwal Dokter** menampilkan sesi per dokter. Tombol yang tidak sesuai peran disembunyikan (server tetap menjadi penjaga akhir).
- **Dokumentasi API**: buka http://localhost:8080/docs/ — Swagger UI memuat spesifikasi OpenAPI 3 dari `/api/openapi.json` (dibangkitkan dari kode). Tekan **Authorize** untuk memasang token JWT atau `X-Api-Key`, lalu coba endpoint langsung dari browser.
- **Akun demo** (sengaja tertulis di sini karena hanya untuk demo):

| Username | Kata sandi | Peran |
|---|---|---|
| `admin` | `admin123` | ADMIN |
| `pendaftaran` | `pendaftaran123` | PENDAFTARAN |
| `dokter` | `dokter123` | DOKTER |
| `perawat` | `perawat123` | PERAWAT |
| `manajemen` | `manajemen123` | MANAJEMEN |

- **Skrip PowerShell** (server harus menyala): `powershell -ExecutionPolicy Bypass -File .\demo.ps1`. Skrip login sebagai petugas, memilih sesi dokter (memakai tanggal terdekat bila hari ini tidak ada jadwal), lalu menjalankan seluruh alur: daftar pasien → antrean → panggil → layani → resep → tutup kunjungan → biaya → lunas → riwayat → FHIR → audit → pendaftaran online publik (tanpa token) → konfirmasi petugas. Port lain: `.\demo.ps1 -Port 9090`.

### Konfigurasi (environment variable)

| Variabel | Default | Keterangan |
|---|---|---|
| `PORT` | `8080` | Port server |
| `API_KEY` | `rahasia-dev` | Nilai header `X-Api-Key` untuk integrasi mesin |
| `JWT_SECRET` | nilai dev | Rahasia tanda tangan token; **wajib diganti di produksi** |
| `DB_URL` | H2 in-memory | mis. `jdbc:postgresql://localhost:5432/simrs` |
| `DB_USER`, `DB_PASSWORD`, `DB_DRIVER` | – | Kredensial & driver database |
| `DB_MIGRATE` | – | Set `true` agar Flyway menjalankan migrasi pada database sungguhan |
| `VCLAIM_BASE_URL` | – | mis. `https://apijkn.bpjs-kesehatan.go.id/vclaim-rest` (sandbox/produksi) |
| `VCLAIM_CONS_ID`, `VCLAIM_SECRET`, `VCLAIM_USER_KEY` | – | Kredensial VClaim; bila kosong endpoint BPJS memberi 503 yang jelas |

Pada database sungguhan (bukan H2 in-memory), aplikasi **memverifikasi** skema lewat
Flyway dan menolak start bila skema tidak cocok. Migrasi hanya dijalankan bila
`DB_MIGRATE=true`, sehingga kesalahan konfigurasi tidak diam-diam mengubah data.

## Daftar endpoint

Base URL: `http://localhost:8080/api`

Dokumentasi interaktif: **http://localhost:8080/docs/** (Swagger UI).
Spesifikasi mentah: **`/api/openapi.json`** — dapat dibuka tanpa kredensial.

### Autentikasi & sistem

| Method | Endpoint | Keterangan |
|---|---|---|
| GET | `/status` | Health check + probe database (publik) |
| POST | `/auth/login` | Login petugas → token JWT (publik) |
| GET | `/openapi.json` | Spesifikasi OpenAPI 3 (publik) |
| GET | `/audit?ukuran=50` | Jejak audit (khusus ADMIN) |

### Master

| Method | Endpoint | Keterangan |
|---|---|---|
| GET | `/poli` | Daftar poli & kuota |
| GET | `/dokter` | Daftar dokter |
| GET | `/jadwal?tanggal=` | Sesi dokter yang berlaku |
| GET | `/dokter/{kode}` | Detail dokter |
| GET | `/dokter/{kode}/jadwal` | Semua sesi satu dokter (Senin–Minggu) |
| POST/PUT/DELETE | `/dokter`, `/dokter/{kode}` | Tulis dokter (ADMIN; DELETE = nonaktifkan) |
| POST/PUT/DELETE | `/jadwal`, `/jadwal/{id}` | Tulis sesi praktik (ADMIN; body memakai `kodeDokter` dan `poliKode`) |
| POST/PUT/DELETE | `/poli`, `/poli/{kode}` | Tulis poli (ADMIN) |

### Pendaftaran online

| Method | Endpoint | Akses | Keterangan |
|---|---|---|---|
| POST | `/pendaftaran-online` | **publik** | Ajukan permintaan (tanggal 0–7 hari ke depan) |
| GET | `/pendaftaran-online/opsi` | **publik** | Pilihan sesi tujuh hari ke depan (tanpa data internal dokter) |
| GET | `/pendaftaran-online/{kode}` | **publik** | Cek status; NIK/BPJS/HP **disamarkan** |
| GET | `/pendaftaran-online?status=&tanggal=` | ADMIN, PENDAFTARAN | Daftar permintaan |
| POST | `/pendaftaran-online/{kode}/konfirmasi` | ADMIN, PENDAFTARAN | Jadikan antrean (`201`; sudah dikonfirmasi → `200` antrean yang sama) |
| POST | `/pendaftaran-online/{kode}/tolak` | ADMIN, PENDAFTARAN | Tolak dengan `alasan` |

> **Peringatan:** endpoint publik ini hanya untuk demo dan **belum memakai rate limiting/antispam**
> (hanya batas satu permintaan tertunda per NIK + poli + tanggal). Jangan dipakai dengan data
> pasien sungguhan sebelum ada perlindungan tambahan.

### Pasien & antrean

| Method | Endpoint | Keterangan |
|---|---|---|
| GET | `/pasien?q=&halaman=1&ukuran=20` | Cari pasien |
| GET | `/pasien/{noRm}` | Detail pasien |
| POST | `/pasien` | Daftar pasien baru |
| PUT | `/pasien/{noRm}` | Ubah data pasien |
| DELETE | `/pasien/{noRm}` | Hapus pasien (jika belum punya antrean) |
| GET | `/pasien/{noRm}/kunjungan` | Riwayat kunjungan pasien |
| POST | `/antrean` | Ambil nomor antrean |
| GET | `/antrean?tanggal=&poli=&status=` | Daftar antrean |
| GET | `/antrean/{kodeBooking}` | Detail antrean |
| PATCH | `/antrean/{kodeBooking}/status` | Ubah status antrean |
| GET | `/antrean/ringkasan?tanggal=` | Ringkasan dashboard |

### Pelayanan klinis

| Method | Endpoint | Keterangan |
|---|---|---|
| GET | `/antrean/{kodeBooking}/kunjungan` | Catatan kunjungan |
| PATCH | `/antrean/{kodeBooking}/kunjungan` | Tutup kunjungan (keluhan, diagnosis ICD-10, catatan) |
| POST | `/antrean/{kodeBooking}/kunjungan/resep` | Tambah baris obat |
| GET | `/antrean/{kodeBooking}/kunjungan/resep` | Daftar obat kunjungan |
| GET | `/antrean/{kodeBooking}/kunjungan/tagihan` | Total biaya kunjungan |
| POST | `/antrean/{kodeBooking}/kunjungan/tagihan` | Tambah baris biaya |
| PATCH | `/antrean/{kodeBooking}/kunjungan/tagihan` | Lunasi tagihan |

### Interoperabilitas SATUSEHAT (FHIR R4)

| Method | Endpoint | Keterangan |
|---|---|---|
| GET | `/fhir/Patient/{noRm}` | Resource `Patient` (`application/fhir+json`) |
| GET | `/fhir/Patient?nama=` | `Bundle` searchset |

### BPJS VClaim

| Method | Endpoint | Keterangan |
|---|---|---|
| GET | `/bpjs/peserta/{noKartu}?tanggal=` | Cek kepesertaan BPJS (ADMIN/PENDAFTARAN) |

### Menguji VClaim tanpa kredensial resmi

Proyek menyertakan **gateway tiruan** (`id.portofolio.simrs.dev.GatewayVclaimTiruan`)
yang meniru kontrak sandbox: memeriksa `X-cons-id`, `X-timestamp`, `X-signature`
(HMAC-SHA256), `user_key`, lalu membalas payload AES-256-CBC.

```bash
# Terminal 1 — gateway tiruan
mvn -q exec:java -Dexec.mainClass=id.portofolio.simrs.dev.JalankanGatewayVclaim

# Terminal 2 — aplikasi diarahkan ke gateway tiruan
VCLAIM_BASE_URL=http://localhost:9100 VCLAIM_CONS_ID=12345 \
VCLAIM_SECRET=rahasia-vclaim VCLAIM_USER_KEY=kunci-pengguna \
mvn -q exec:java
```

Kredensial sandbox resmi cukup mengganti base URL dan tiga nilai di atas; kode klien tidak berubah.

## Contoh pemakaian (curl)

```bash
# 0. Login petugas -> token
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"pendaftaran","password":"pendaftaran123"}' | jq -r .response.token)

# 1. Daftar pasien (idempoten: aman dikirim ulang dengan kunci yang sama)
curl -X POST http://localhost:8080/api/pasien \
  -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: daftar-budi-001" \
  -d '{"nik":"3509011705900001","noBpjs":"0001234567890","nama":"Budi Santoso",
       "jenisKelamin":"L","tanggalLahir":"1990-05-17","alamat":"Jember","noHp":"081234567890"}'

# 2. Ambil antrean Poli Umum (ganti tanggal dengan hari ini)
curl -X POST http://localhost:8080/api/antrean \
  -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN" \
  -d '{"noRm":"RM-000001","kodePoli":"UMU","tanggal":"2026-12-08","jenisPasien":"JKN"}'

# 3. Panggil & layani pasien (oleh dokter)
curl -X PATCH http://localhost:8080/api/antrean/20261208UMU001/status \
  -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN_DOKTER" \
  -d '{"status":"DIPANGGIL"}'

# 4. Tutup kunjungan dengan diagnosis ICD-10
curl -X PATCH http://localhost:8080/api/antrean/20261208UMU001/kunjungan \
  -H "Content-Type: application/json" -H "Authorization: Bearer $TOKEN_DOKTER" \
  -d '{"keluhan":"Demam 3 hari","diagnosis":"A91","catatan":"Istirahat 3 hari"}'

# 5. Ambil data pasien dalam format FHIR
curl http://localhost:8080/api/fhir/Patient/RM-000001 \
  -H "Authorization: Bearer $TOKEN"
```

Contoh respons saat ambil antrean:

```json
{
  "metadata": { "code": 201, "message": "Data berhasil dibuat" },
  "response": {
    "kodeBooking": "20261208UMU001",
    "nomorAntrean": "UMU-001",
    "tanggal": "2026-12-08",
    "jenisPasien": "JKN",
    "status": "MENUNGGU",
    "poli": { "kode": "UMU", "nama": "Poli Umum", "kuotaHarian": 50 },
    "dokter": { "kodeDokter": "D001", "nama": "dr. Budi Santoso, Sp.PD", "...": "..." },
    "pasien": { "noRm": "RM-000001", "nama": "Budi Santoso", "...": "..." }
  }
}
```

Contoh respons error (validasi):

```json
{ "metadata": { "code": 400, "message": "NIK harus 16 digit angka" } }
```

## Struktur proyek

```
src/main/java/id/portofolio/simrs/
├── Main.java                 # menjalankan server
├── config/                   # JAX-RS, auth JWT & RBAC, audit, idempotensi, request-id, error handler
├── entity/                   # entitas JPA: Pasien, Poli, Antrean, Dokter, JadwalDokter,
│                             #   Kunjungan, Resep, Tagihan, TagihanItem, PendaftaranOnline, AuditLog, IdempotencyRecord
├── dto/                      # request/response + validasi
├── service/                  # logika bisnis, transaksi database, migrasi Flyway
└── resource/                 # endpoint REST (termasuk FHIR)
src/main/resources/db/migration/            # skema: V1 awal … V6 pendaftaran online & penjamin
src/main/resources/web/index.html           # halaman demo (HTML + JavaScript)
src/main/resources/web/docs/index.html      # Swagger UI (aset dari webjar lokal)
src/main/java/.../config/OpenApiConfig.java # spesifikasi OpenAPI dari anotasi resource
src/test/java/.../                          # pengujian end-to-end lewat HTTP
.github/workflows/ci.yml                    # CI: build & jalankan seluruh tes
```

## Pengembangan berikutnya

- Rate limiting dan antispam (mis. captcha/OTP) untuk pendaftaran online publik
- Dockerfile + docker-compose (aplikasi + PostgreSQL) agar mudah dijalankan reviewer
- Kirim otomatis data kunjungan/resep ke SATUSEHAT (saat ini baru pemetaan baca)
- VClaim: SEP, rujukan, dan antrean online (bukan baru cek kepesertaan)
- Daftar petugas di database (menggantikan akun demo di kode) + manajemen sesi/refresh token
- Rate limiting, TLS, dan panduan backup/restore untuk produksi
- Deploy ke WildFly / Payara sebagai WAR
