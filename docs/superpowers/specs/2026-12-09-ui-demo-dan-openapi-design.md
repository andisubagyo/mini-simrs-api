# Desain: UI Demo Lengkap + OpenAPI/Swagger

Tanggal: 2026-12-09
Status: disetujui (rekomendasi A/A/ya/ya)

## Maksud dan alasan

Mini SIMRS sudah punya backend yang lengkap (kunjungan, resep, tagihan, FHIR,
audit), tetapi halaman demo hanya menampilkan pendaftaran, papan antrean, dan
satu tombol catatan klinis. Reviewer portofolio tidak bisa melihat sebagian
besar fitur tanpa menulis `curl` sendiri. Dokumentasi API juga belum ada.

Tujuan pekerjaan ini: **seluruh kapabilitas backend bisa dilihat dan dicoba
dari browser**, dan **API terdokumentasi secara interaktif** — tanpa menambah
build step frontend dan tanpa mengubah kontrak API yang sudah ada.

## Sasaran

1. Halaman demo (`/`) menampilkan dan mengoperasikan resep, tagihan, riwayat
   kunjungan, dan FHIR.
2. Swagger UI di `/docs` memuat OpenAPI 3 dari `/api/openapi.json` yang
   **dibangkitkan dari kode** (anotasi JAX-RS yang sudah ada + anotasi
   `@Operation`/`@Tag` yang ditambahkan).
3. `demo.ps1` diperbaiki: login JWT, memilih sesi dokter (`jadwalId`), dan
   mencontohkan alur klinis sampai lunas + FHIR + audit.
4. Tes regresi end-to-end untuk ketiga hal di atas.

## Bukan sasaran

- Tidak ada endpoint tulis baru (dokter/jadwal tetap baca saja).
- Tidak mengubah skema database, migrasi, atau kontrak respons yang ada.
- Tidak menambah framework frontend, bundler, atau npm.
- Tidak mengganti mekanisme auth; Swagger UI hanya dokumentasi.

## Keputusan yang sudah diambil

| Keputusan | Pilihan | Alasan |
|---|---|---|
| Sumber OpenAPI | Dibangkitkan dari kode (`swagger-jaxrs2-jakarta` 2.2.22) | Tidak bisa basi; endpoint baru otomatis muncul |
| Swagger UI | `org.webjars:swagger-ui:5.17.14`, disajikan lokal | Tanpa CDN; demo tetap jalan offline |
| Bentuk UI | Satu halaman + `<dialog>` detail | Mengikuti pola file tunggal yang ada |
| Hak akses UI | Tombol disembunyikan sesuai peran | Server tetap penjaga utama; UI tidak menawarkan aksi yang pasti 403 |
| `demo.ps1` | Diperbaiki sekalian | Sekarang gagal 400 karena tidak mengirim `jadwalId` |

## Bagian 1 — Halaman demo

File: `src/main/resources/web/index.html` (tetap satu file, tanpa build).

### Perubahan struktur

```
header: login (username, password) + label "Masuk sebagai Nama (PERAN)"
main (grid 2 kolom, seperti sekarang)
├── kolom kiri
│   ├── 1. Daftar Pasien Baru           (tidak berubah)
│   ├── 2. Ambil Nomor Antrean          (tidak berubah)
│   └── 3. Riwayat Pasien               (BARU)
│         [pilih pasien ▾] [Tampilkan]
│         tabel: tanggal | poli | dokter | diagnosis | status | resep
└── kolom kanan
    ├── ringkasan per poli              (tidak berubah)
    └── Papan Antrean Hari Ini          (+ tombol "Detail" per baris)

<dialog id="detail">  (BARU)
  judul: Detail — {nomorAntrean} · {nama pasien} · {poli}
  tab: [Klinis] [Resep] [Tagihan] [FHIR]
  ├── Klinis : status kunjungan, keluhan/diagnosis/catatan, form tutup kunjungan
  ├── Resep  : tabel obat + form tambah (obat, dosis, jumlah, aturan pakai)
  ├── Tagihan: tabel item + total + status; form tambah biaya; tombol "Lunasi"
  └── FHIR   : <pre> JSON /fhir/Patient/{noRm} + tombol "Muat ulang"
```

Dialog memuat datanya saat dibuka dan setelah setiap aksi. Segarkan berkala
5 detik hanya menyentuh papan antrean dan ringkasan (dialog tidak di-render
ulang diam-diam).

### Aturan peran di UI

Peran disimpan dari respons login (`sessionStorage`), UI memetakan:

| Aksi | ADMIN | PENDAFTARAN | DOKTER | PERAWAT | MANAJEMEN |
|---|---|---|---|---|---|
| Ubah status antrean | ✅ | ✅ | ✅ | ✅ | – |
| Tutup kunjungan / tambah resep | ✅ | – | ✅ | ✅ | – |
| Lihat tagihan | ✅ | ✅ | – | – | ✅ |
| Tambah biaya / lunasi | ✅ | ✅ | – | – | – |
| Riwayat pasien | ✅ | – | ✅ | ✅ | – |
| FHIR | ✅ | ✅ | ✅ | ✅ | – |

Tombol yang tidak berhak tidak ditampilkan. Bila tab/aksi kosong, tampilkan
kalimat penjelas (mis. "Riwayat klinis hanya untuk peran klinis"). Semua
`api()` tetap menangani 403/401 dengan pesan dari server.

### Detail teknis UI

- `api()` diperluas supaya bisa meminta path non-`/api` (FHIR sudah di `/api`,
  jadi tidak perlu) dan tetap mengirim `Authorization`.
- `<dialog>` memakai `showModal()`/`close()` bawaan browser; fokus kembali ke
  tombol asal setelah ditutup.
- Semua teks dari server masuk lewat `textContent` (pola `el()` yang sudah ada).
- Tab disimpan di state lokal; aksi sukses memuat ulang tab aktif.
- Tanpa JavaScript framework, tanpa tambahan file CSS/JS.

## Bagian 2 — OpenAPI + Swagger UI

### Dependensi (`pom.xml`)

```xml
<dependency>
  <groupId>io.swagger.core.v3</groupId>
  <artifactId>swagger-jaxrs2-jakarta</artifactId>
  <version>2.2.22</version>
</dependency>
<dependency>
  <groupId>org.webjars</groupId>
  <artifactId>swagger-ui</artifactId>
  <version>5.17.14</version>
</dependency>
```

### Kelas baru: `config/OpenApiConfig.java`

- `@OpenAPIDefinition` dengan `info` (judul, versi 1.0.0, deskripsi singkat),
  `servers = /api`, dan `@SecurityScheme`:
  - `bearerAuth` (HTTP bearer, JWT)
  - `apiKeyAuth` (header `X-Api-Key`)
- Klas ini didaftarkan di `AppConfig` agar ikut dipindai.

### Anotasi pada resource

- `@Tag` per kelas: Pasien, Antrean, Klinis (kunjungan/resep), Tagihan,
  Master, Auth, Audit, FHIR, BPJS.
- `@Operation(summary=..., description=...)` pada endpoint utama (minimal
  semua POST/PATCH/PUT/DELETE dan GET yang punya parameter).
- `@SecurityRequirement(name = "bearerAuth")` pada kelas yang butuh auth;
  endpoint publik (`/status`, `/auth/login`, `/openapi.json`) tanpa itu.
- Tidak perlu `@Schema` detail untuk setiap DTO; pemindaian otomatis cukup.

### Penyajian

- `OpenApiResource` dari swagger-jaxrs2 memetakan `/api/openapi.json` (dan
  `.yaml`) karena base URI aplikasi `/api/`.
- `AuthFilter.PUBLIK` ditambah `openapi.json` dan `openapi.yaml` supaya
  dokumentasi bisa dibuka tanpa login. Endpoint data tetap terlindungi.
- `Main.start` menambah static handler kedua:
  `CLStaticHttpHandler(classloader, "META-INF/resources/webjars/")` di prefix
  `/webjars`.
- File baru `src/main/resources/web/docs/index.html`: halaman Swagger UI
  (css + bundle dari `/webjars/swagger-ui/5.17.14/`), URL spec
  `/api/openapi.json`, `persistAuthorization: true` supaya token tidak hilang
  saat refresh, dan tombol "Authorize" tersedia untuk bearer/API key.
- Tautan "Dokumentasi API" di header halaman demo (target `_blank`).

Catatan: `JejakFilter` juga akan mencatat akses `/openapi.json` dan `/docs`;
tidak perlu diubah.

## Bagian 3 — `demo.ps1`

Ditulis ulang mengikuti alur nyata:

1. Login `pendaftaran` → token.
2. `GET /jadwal?tanggal=hari ini` → pilih sesi pertama; berhenti dengan pesan
   jelas bila tidak ada sesi hari itu.
3. Daftar pasien (NIK/BPJS acak).
4. Ambil antrean dengan `jadwalId` hasil langkah 2.
5. Login `dokter` → `DIPANGGIL`, `DILAYANI`.
6. Tambah resep; tutup kunjungan dengan diagnosis ICD-10.
7. Login `pendaftaran` → tambah biaya, `lunas=true`.
8. `GET /fhir/Patient/{noRm}`; login `admin` → `GET /audit?ukuran=5`.
9. Setiap kegagalan menampilkan `metadata.message` server dan skrip berhenti
   dengan exit code bukan nol.

Skrip memakai `Invoke-RestMethod` dengan header `Authorization`; API key
tidak lagi dipakai karena alur yang dicontohkan adalah alur petugas.

## Bagian 4 — Tes

Tes baru `src/test/java/id/portofolio/simrs/DemoDanDokumentasiTest.java`
(server sungguhan di port sendiri, pola sama dengan tes lain):

1. `/api/openapi.json` → 200 tanpa kredensial; berisi `"openapi"`,
   path `/antrean`, `securitySchemes.bearerAuth`, `securitySchemes.apiKeyAuth`.
2. `/api/openapi.json` mendokumentasikan endpoint klinis: path
   `/antrean/{kodeBooking}/kunjungan/resep` dan `/antrean/{kodeBooking}/kunjungan/tagihan`.
3. `/docs/` → 200 `text/html`, memuat `swagger-ui` dan `/api/openapi.json`.
4. Aset webjar `/webjars/swagger-ui/5.17.14/swagger-ui.css` → 200.
5. `/` memuat penanda UI baru: `Riwayat Pasien`, `Resep`, `Tagihan`, `FHIR`,
   `Detail`, dan tautan `docs/`.
6. Endpoint data tetap 401 tanpa kredensial (regresi auth setelah perubahan
   daftar PUBLIK) — mis. `/api/pasien`, `/api/antrean`.

Semua 95 tes lama harus tetap hijau.

## Berkas yang disentuh

| Berkas | Perubahan |
|---|---|
| `pom.xml` | +2 dependency |
| `config/OpenApiConfig.java` | baru |
| `config/AuthFilter.java` | +2 path publik |
| `config/AppConfig.java` | daftar OpenApiConfig |
| `Main.java` | static handler `/webjars` |
| `resource/*.java` | anotasi `@Tag`/`@Operation`/`@SecurityRequirement` |
| `src/main/resources/web/index.html` | dialog detail, riwayat, peran, tautan docs |
| `src/main/resources/web/docs/index.html` | baru (Swagger UI) |
| `demo.ps1` | ditulis ulang |
| `DemoDanDokumentasiTest.java` | baru |
| `README.md` | bagian dokumentasi API + demo |

## Risiko dan penanganan

- **Pemindaian swagger di Jersey/Grizzly embedded** — kombinasi umum dan
  didukung; bila gagal saat implementasi, cadangannya adalah `openapi.yaml`
  statis di `src/main/resources/web/` (keputusan ini dicatat ulang).
- **Ukuran JAR** bertambah beberapa MB karena aset Swagger UI; dapat diterima
  untuk demo portofolio.
- **Shade plugin** harus ikut membawa `META-INF/resources/webjars` dan
  `META-INF/services`; transformer Services sudah ada, aset webjar ikut
  otomatis. Diverifikasi dengan menjalankan JAR hasil `package`.
- **Dialog + refresh berkala**: dialog tidak ikut di-render ulang oleh timer
  agar isian form tidak hilang; hanya data dialog yang dimuat ulang setelah
  aksi.

## Yang diserahkan ke pelaksana

- Nama persis tab, urutan kolom tabel, dan teks bantuan.
- Cara memetakan `hari` jadwal (sudah diselesaikan server; skrip memakai
  `/jadwal?tanggal=`).
- Gaya visual dialog mengikuti variabel CSS yang sudah ada.
