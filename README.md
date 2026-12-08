# Mini SIMRS REST API

REST API sederhana untuk **pendaftaran pasien dan antrean poli rawat jalan** rumah sakit.
Konsepnya meniru alur di SIMRS dan **Antrean Online BPJS (Mobile JKN)**: ada nomor rekam medis, kode booking, nomor antrean, kuota poli, dan status antrean.

Dibangun dengan teknologi **Java EE / Jakarta EE**:

| Teknologi | Fungsi di proyek |
|---|---|
| **Jakarta REST (JAX-RS)** (Jersey 3) | Endpoint REST API |
| **Jakarta Persistence (JPA)** (Hibernate 6) | Akses database (ORM) |
| **Jakarta Bean Validation** | Validasi input (NIK 16 digit, BPJS 13 digit, dll.) |
| **Jakarta Dependency Injection** (HK2) | Injeksi service ke resource |
| **Grizzly** | HTTP server embedded (bisa jalan tanpa install app server) |
| **H2 / MySQL / PostgreSQL** | Database |
| **JUnit 5** | Pengujian end-to-end lewat HTTP |

## Fitur

- **Pasien**: CRUD dan pencarian (nama/NIK/no BPJS), nomor RM otomatis (`RM-000001`), tolak NIK/BPJS ganda.
- **Antrean**: ambil nomor (`INT-001`) dan kode booking (`20261208INT001`), dengan aturan:
  - satu pasien hanya satu antrean per poli per hari,
  - tidak boleh melebihi kuota harian poli,
  - pasien JKN wajib punya nomor BPJS,
  - nomor antrean aman dari pendaftaran bersamaan (*pessimistic lock*).
- **Alur status antrean** yang terkontrol: `MENUNGGU → DIPANGGIL → DILAYANI → SELESAI` (atau `BATAL`), tidak bisa loncat.
- **Ringkasan dashboard** per poli: total, sisa kuota, menunggu, dilayani, selesai, nomor terakhir dipanggil.
- **Keamanan**: setiap request wajib header `X-Api-Key`.
- **Format respons seragam** ala web service BPJS:

```json
{ "metadata": { "code": 200, "message": "OK" }, "response": { ... } }
```

## Cara menjalankan

Kebutuhan: **JDK 17+** dan **Maven 3.8+**.

```bash
mvn test            # jalankan 15 skenario pengujian
mvn exec:java       # jalankan server di http://localhost:8080
```

Atau buat file JAR mandiri:

```bash
mvn package
java -jar target/mini-simrs-api.jar
```

### Demo

- **Halaman web**: buka http://localhost:8080/ untuk mendaftarkan pasien, mengambil nomor antrean, dan mengelola papan antrean. Tombol *Isi data contoh* mengisi form otomatis.
- **Skrip PowerShell** (server harus menyala): `powershell -ExecutionPolicy Bypass -File .\demo.ps1`

### Konfigurasi (environment variable)

| Variabel | Default | Keterangan |
|---|---|---|
| `PORT` | `8080` | Port server |
| `API_KEY` | `rahasia-dev` | Nilai header `X-Api-Key` |
| `DB_URL` | H2 in-memory | mis. `jdbc:mysql://localhost:3306/simrs` |
| `DB_USER`, `DB_PASSWORD`, `DB_DRIVER` | – | Kredensial & driver database |

Untuk MySQL/PostgreSQL, tambahkan dependency driver-nya di `pom.xml`
(`com.mysql:mysql-connector-j` atau `org.postgresql:postgresql`).

## Daftar endpoint

Base URL: `http://localhost:8080/api`

| Method | Endpoint | Keterangan |
|---|---|---|
| GET | `/status` | Health check (tanpa API key) |
| GET | `/poli` | Daftar poli & kuota |
| GET | `/pasien?q=&halaman=1&ukuran=20` | Cari pasien |
| GET | `/pasien/{noRm}` | Detail pasien |
| POST | `/pasien` | Daftar pasien baru |
| PUT | `/pasien/{noRm}` | Ubah data pasien |
| DELETE | `/pasien/{noRm}` | Hapus pasien (jika belum punya antrean) |
| POST | `/antrean` | Ambil nomor antrean |
| GET | `/antrean?tanggal=&poli=&status=` | Daftar antrean |
| GET | `/antrean/{kodeBooking}` | Detail antrean |
| PATCH | `/antrean/{kodeBooking}/status` | Ubah status antrean |
| GET | `/antrean/ringkasan?tanggal=` | Ringkasan untuk dashboard |

## Contoh pemakaian (curl)

```bash
# 1. Daftar pasien
curl -X POST http://localhost:8080/api/pasien \
  -H "Content-Type: application/json" -H "X-Api-Key: rahasia-dev" \
  -d '{"nik":"3509011705900001","noBpjs":"0001234567890","nama":"Budi Santoso",
       "jenisKelamin":"L","tanggalLahir":"1990-05-17","alamat":"Jember","noHp":"081234567890"}'

# 2. Ambil antrean Poli Penyakit Dalam (ganti tanggal dengan hari ini)
curl -X POST http://localhost:8080/api/antrean \
  -H "Content-Type: application/json" -H "X-Api-Key: rahasia-dev" \
  -d '{"noRm":"RM-000001","kodePoli":"INT","tanggal":"2026-12-08","jenisPasien":"JKN"}'

# 3. Panggil pasien
curl -X PATCH http://localhost:8080/api/antrean/20261208INT001/status \
  -H "Content-Type: application/json" -H "X-Api-Key: rahasia-dev" \
  -d '{"status":"DIPANGGIL"}'

# 4. Lihat ringkasan dashboard
curl "http://localhost:8080/api/antrean/ringkasan?tanggal=2026-12-08" -H "X-Api-Key: rahasia-dev"
```

Contoh respons saat ambil antrean:

```json
{
  "metadata": { "code": 201, "message": "Data berhasil dibuat" },
  "response": {
    "kodeBooking": "20261208INT001",
    "nomorAntrean": "INT-001",
    "tanggal": "2026-12-08",
    "jenisPasien": "JKN",
    "status": "MENUNGGU",
    "poli": { "kode": "INT", "nama": "Poli Penyakit Dalam", "kuotaHarian": 30 },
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
├── config/                   # konfigurasi JAX-RS, filter API key, error handler, JSON
├── entity/                   # entitas JPA: Pasien, Poli, Antrean
├── dto/                      # request/response + validasi
├── service/                  # logika bisnis & transaksi database
└── resource/                 # endpoint REST
src/main/resources/web/index.html           # halaman demo (HTML + JavaScript)
src/test/java/.../ApiIntegrationTest.java   # 15 skenario uji end-to-end
```

## Pengembangan berikutnya

- Integrasi ke API BPJS (VClaim / Antrean Online) dengan tanda tangan `X-signature` (HMAC-SHA256)
- Kirim data kunjungan ke SATUSEHAT (format FHIR)
- Login petugas dengan JWT dan hak akses per peran
- Deploy ke WildFly / Payara sebagai WAR
