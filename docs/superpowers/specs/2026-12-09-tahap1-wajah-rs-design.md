# Desain: Tahap 1 — Wajah RS (master mengikuti situs, pendaftaran online, penjamin)

Tanggal: 2026-12-09
Status: menunggu persetujuan
Arah: A (cermin situs), cara membangun: master diperluas + endpoint aditif di atas kontrak lama
Alur pendaftaran online: permintaan → konfirmasi petugas (disetujui pengguna)

## Maksud dan alasan

mini-simrs-api sudah menutup alur rawat jalan digital (pasien, poli, jadwal,
antrean, kunjungan, resep, tagihan, FHIR baca, VClaim cek kepesertaan, RBAC,
audit, OpenAPI, UI demo). Yang membuatnya belum "terasa seperti rumah sakit
nyata" adalah datanya: hanya 5 poli, 3 dokter contoh, tanpa pendaftaran
online, dan tanpa konsep penjamin pembayaran.

Situs RSU Unmuh Jember (`rsuunmuhjember.com`) menampilkan 17 poli/klinik,
jadwal **per dokter** dalam tabel tujuh hari, pendaftaran lewat datang
langsung atau WhatsApp (dibalas petugas), serta menu layanan lain (rawat
inap, IGD, penunjang, vaksin). Tahap 1 mengambil tiga hal yang paling
terlihat dan paling murah untuk dibangun dengan benar:

1. **Master mengikuti struktur situs** — 17 poli dan jadwal per dokter.
2. **Pendaftaran online** — pasien mengajukan, petugas mengonfirmasi.
3. **Penjamin pembayaran** — TUNAI / BPJS / ASURANSI sebagai snapshot di
   kunjungan.

Tujuannya: reviewer yang membuka `/` langsung melihat RS dengan layanan
lengkap dan alur yang masuk akal, dan API menunjukkan backend yang menangani
alur kerja petugas, bukan hanya CRUD.

## Sasaran

1. `GET /poli` mengembalikan 18 poli (5 lama dipertahankan, 13 ditambah);
   `GET /jadwal` dan endpoint baru per dokter menampilkan sesi tujuh hari.
2. Endpoint master tulis (ADMIN): poli, dokter, jadwal.
3. Pendaftaran online publik: ajukan → cek status → petugas konfirmasi
   (membuat antrean lewat `AntreanService.ambilNomor`) atau tolak.
4. Penjamin tercatat di kunjungan saat dibuka, diturunkan dari antrean dan
   permintaan online; tampil di UI detail tagihan.
5. UI demo: form daftar online publik, panel permintaan untuk petugas, dan
   tampilan jadwal per dokter.
6. Tes end-to-end baru + tes lama tetap hijau (dengan penyesuaian yang
   disebut di bagian Tes).
7. README, `demo.ps1`, dan anotasi OpenAPI diperbarui.

## Bukan sasaran

- Tidak mengganti `jenisPasien` (JKN/UMUM). Kontrak publik tidak berubah.
- Tidak ada rawat inap, IGD, penunjang medis, farmasi/stok, vaksin, atau
  SATUSEHAT tulis — itu Tahap 2–3.
- Tidak ada rate limiting / antispam sungguhan; hanya batas satu permintaan
  tertunda per NIK per poli per hari, dan README menyebut risikonya.
- Tidak ada upload dokumen (KTP, surat rujukan) di pendaftaran online.
- Tidak ada UI admin untuk CRUD master; cukup Swagger UI.
- Tidak mengubah skema tabel lama selain kolom tambahan yang dibutuhkan.

## Anti-sasaran (gagal walau teknis jalan)

- Data dokter/pasien nyata dari situs ikut tersalin. Nama dokter **fiktif**;
  hanya struktur poli dan pola jam yang meniru situs, dan README menyebutnya.
- Pendaftaran online menjadi jalur pintas yang melewati aturan antrean
  (kuota sesi, satu antrean aktif, jadwal berlaku). Konfirmasi **wajib**
  memanggil `AntreanService.ambilNomor`, tidak menulis tabel antrean sendiri.
- NIK/BPJS dari permintaan publik bocor lewat `GET /pendaftaran-online/{kode}`.
  Respons publik selalu disamarkan.

## Kendala yang ditemukan

| Kendala | Dampak |
|---|---|
| `AuthFilter.PUBLIK` mencocokkan path **persis**, bukan pola | Daftar online publik butuh aturan per (method, path-pola); filter diperluas |
| `ApiIntegrationTest.daftarPoli` mengharapkan tepat 5 poli | Tes disesuaikan menjadi 17 |
| `JadwalDokterTest` memakai `response[0]` (butuh sesi INT Senin 08.00) dan sesi Senin berkuota ≤ 2 | Tes diubah memilih sesi berdasarkan kriteria (kode poli, hari, kuota), bukan indeks — lebih tahan terhadap data seed baru |
| `JadwalDokterTest` butuh jadwal selain Senin | Data seed baru harus tetap punya sesi non-Senin |
| Ringkasan dashboard menghitung semua poli | `RingkasanQueryTest` sudah memakai `>= 5`, aman; query tetap ≤ 2 |
| Seed hanya dijalankan bila tabel kosong | Database lama tidak otomatis mendapat poli baru; README menyebut reset H2 in-memory, dan migrasi V6 menyiapkan tabel/kolom saja (data seed tetap lewat `isiPoliBilaKosong`) |
| Pendaftaran online publik tanpa login | NIK/BPJS asli bisa masuk ke data demo; README memperingatkan, dan respons publik disamarkan |

## Pendekatan yang dipertimbangkan

1. **Master diperluas + pendaftaran publik aditif** — dipilih.
   Semua endpoint baru; `jenisPasien` tidak berubah; konfirmasi memakai ulang
   `AntreanService`; penjamin berupa snapshot. Risiko kecil, hasil terlihat
   cepat, aturan antrean tetap satu pintu.
2. **Ganti `jenisPasien` menjadi `penjamin` di seluruh sistem** — domain lebih
   bersih, tetapi merusak kontrak, migrasi data, dan ~12 tes; ditolak.
3. **Daftar online langsung membuat pasien + antrean** — paling sedikit kode,
   tetapi tidak ada ruang konfirmasi/penolakan dan data pasien publik langsung
   menjadi data resmi; ditolak sesuai keputusan pengguna.

## Keputusan yang sudah diambil

| Keputusan | Pilihan | Alasan |
|---|---|---|
| Alur daftar online | Permintaan → konfirmasi petugas | Disetujui pengguna; mencerminkan WhatsApp + balasan petugas |
| Master | 5 poli lama dipertahankan, 13 ditambah | `UMU` dipakai belasan tes; identitas poli stabil |
| Nama dokter | Fiktif, pola jam meniru situs | Etika portofolio; tidak memakai identitas orang nyata |
| Konfirmasi | Memanggil `AntreanService.ambilNomor` di transaksi yang sama | Kuota, lock, dan aturan status tidak terduplikasi |
| Penjamin | Snapshot di `kunjungan` (kolom baru), bukan pengganti `jenisPasien` | Kontrak lama aman; migrasi lanjutan terisolasi |
| Endpoint publik | `POST /pendaftaran-online`, `GET /pendaftaran-online/{kode}`, `GET /pendaftaran-online/opsi` | Satu jalur publik yang eksplisit, mudah diaudit/dibatasi nanti |
| Kode permintaan | `ONL-YYMMDD-` + 4 karakter acak alfanumerik, unik | Tidak bisa ditebak berurutan |
| UI | Form publik + panel petugas; CRUD master hanya di Swagger | Menjaga ukuran halaman demo tetap satu file |
| Expiry | Tidak ada pekerjaan latar; petugas menolak manual | Tidak menambah scheduler hanya untuk demo |
| Jendela tanggal | Submit: hari ini s/d 7 hari ke depan, harus cocok sesi. Konfirmasi: tanggal lampau ditolak `409` | Selaras dengan `/opsi`; mencegah antrean bertanggal masa lalu |
| Pencocokan pasien | `noRm` eksplisit harus setuju dengan NIK permintaan; tanpa `noRm`: NIK dulu, BPJS kedua; konflik → `409` | Satu aturan deterministik; tidak menempelkan data ke pasien salah |
| BPJS saat submit | Wajib bila `penjamin=BPJS` (`400`) | Konfirmasi tidak pernah mentok di validasi JKN |
| Batas transaksi konfirmasi | Tambah varian `ambilNomor(em, …)` dan pasien `(em, …)` bergaya `KunjunganService.bukaBilaBelum` | Satu transaksi sungguhan, bukan dua tx bersarang |
| Hapus master | Dokter → nonaktif (`aktif=false`); poli/jadwal → hapus keras, `409` bila direferensikan | Rekam medis tidak boleh kehilangan aktor; FK aman |
| Konfirmasi ulang | `DIKONFIRMASI` → `200` dengan antrean yang sama (replay); `DITOLAK` → `409` | Aman untuk klik ganda; respons sama dengan sukses pertama |
| Balapan permintaan publik | Kolom `slot_pending` (0 saat tertunda, id saat selesai) + unique index | Mengikuti pola `antrean.slot_aktif`; DB yang menegakkan, bukan cek-lalu-siimpan |

## Bagian 1 — Data master mengikuti situs

### Pemetaan poli (kode stabil)

| Kode | Nama | Sumber di situs |
|---|---|---|
| `UMU` | Poli Umum (lama, tetap) | — |
| `INT` | Spesialis Penyakit Dalam | ada |
| `ANA` | Spesialis Anak | ada |
| `OBG` | Spesialis Obsgyn | ada |
| `GIG` | Gigi Umum | ada |
| `KIA` | Klinik KIA | ada |
| `ORT` | Spesialis Ortopedi dan Traumatologi | ada |
| `LAK` | Klinik Laktasi | ada |
| `PAR` | Spesialis Paru | ada |
| `BED` | Spesialis Bedah | ada |
| `VAK` | Klinik Vaksin | ada |
| `BMI` | Spesialis Bedah Mulut | ada |
| `KGJ` | Spesialis Konservasi Gigi | ada |
| `JAN` | Spesialis Jantung dan Pembuluh Darah | ada |
| `MTA` | Spesialis Mata | ada |
| `PSI` | Psikolog Klinis | ada |
| `SAR` | Spesialis Saraf | ada |
| `THT` | Spesialis THT | ada |

Total 18 baris (17 klinik situs + `UMU` yang memang sudah ada). Kuota harian
poli 20–60 sesuai volume yang wajar; kuota detail ditentukan per sesi dokter.

### Seed dokter & jadwal

- Sekitar 15–18 dokter fiktif, satu per poli (beberapa poli boleh berbagi
  dokter seperti situs: Laktasi dan Obsgyn).
- Pola jam mengikuti situs: pagi (07.00–12.00), siang/sore (13.00–18.00),
  malam (18.00–21.00), dan akhir pekan.
- **Data seed lama dipertahankan** agar perilaku demo stabil; jadwal baru
  ditambahkan. Sesi uji khusus tetap ada: `INT` Senin 08.00–12.00 kuota 15,
  `ANA` Senin 13.00–15.00 kuota 2 (uji kuota), `GIG` Rabu 09.00–12.00,
  `INT` Jumat 08.00–11.00.
- Seed tetap dijalankan hanya bila tabel kosong (`isiPoliBilaKosong`), jadi
  database sungguhan tidak berubah diam-diam.

### Endpoint master

| Method | Endpoint | Akses | Keterangan |
|---|---|---|---|
| GET | `/poli` | semua yang login | tetap |
| POST / PUT / DELETE | `/poli`, `/poli/{kode}` | ADMIN | buat/ubah/hapus; hapus ditolak bila dipakai jadwal atau antrean |
| GET | `/dokter` | tetap | tetap |
| GET | `/dokter/{kode}` | tetap | detail dokter |
| GET | `/dokter/{kode}/jadwal` | tetap | semua sesi dokter (tujuh hari), urut hari & jam — **tampilan seperti situs** |
| POST / PUT / DELETE | `/dokter`, `/dokter/{kode}` | ADMIN | `kodeDokter`, nama, spesialisasi, `noSip`, aktif |
| POST / PUT / DELETE | `/jadwal`, `/jadwal/{id}` | ADMIN | dokter, poli, hari, jam, kuota; hapus ditolak bila sudah dipakai antrean |
| GET | `/jadwal?tanggal=` | tetap | tidak berubah |

Validasi tulis master memakai Bean Validation yang sudah ada (hari dari
enumerasi, `jamSelesai > jamMulai`, `kuota > 0`, dokter/poli harus ada).
Setiap perubahan dicatat `AuditService`.

**Semantik hapus:** `DELETE /dokter/{kode}` tidak menghapus baris (rekam
medis harus tetap punya aktor) melainkan `aktif=false`; dokter nonaktif tidak
muncul di `GET /dokter` dan jadwalnya tidak dijual untuk pendaftaran baru,
tetapi antrean/kunjungan lama tetap utuh. `DELETE /poli/{kode}` dan
`DELETE /jadwal/{id}` menghapus keras, dan ditolak `409` bila masih
direferensikan `jadwal_dokter`, `antrean`, atau permintaan
`pendaftaran_online` yang tertunda.

## Bagian 2 — Pendaftaran online (permintaan → konfirmasi)

### Entitas baru `PendaftaranOnline`

| Kolom | Isi |
|---|---|
| `id` | PK |
| `kode` | `ONL-YYMMDD-XXXX`, unik |
| `nama`, `nik`, `no_bpjs`, `no_hp`, `jenis_kelamin`, `tanggal_lahir` | data pengaju |
| `poli_kode`, `jadwal_id`, `tanggal` | tujuan kunjungan |
| `keluhan` | maks 500 |
| `penjamin` | `TUNAI` / `BPJS` / `ASURANSI` |
| `nomor_polis` | wajib bila `ASURANSI` |
| `status` | `MENUNGGU_KONFIRMASI` → `DIKONFIRMASI` / `DITOLAK` |
| `slot_pending` | `0` selama `MENUNGGU_KONFIRMASI`, berubah jadi `id` saat selesai — penegak unik satu permintaan tertunda (pola sama dengan `antrean.slot_aktif`) |
| `alasan_tolak` | diisi saat ditolak |
| `pasien_id`, `antrean_id` | terisi setelah konfirmasi |
| `dibuat_pada`, `ditangani_pada`, `ditangani_oleh` | jejak |

Relasi tambahan: `pendaftaran_online.antrean_id` (nullable, unik) supaya
antrean hasil konfirmasi bisa ditelusuri ke permintaannya (arah relasi dipilih
satu arah untuk menghindari foreign key melingkar); `kunjungan`
mendapat `penjamin` dan `nomor_polis`.

### Endpoint

| Method | Endpoint | Akses | Perilaku |
|---|---|---|---|
| POST | `/pendaftaran-online` | **publik** | validasi (NIK 16 digit, jenis kelamin, tanggal lahir lampau, keluhan, penjamin, nomor BPJS bila `BPJS`, nomor polis bila `ASURANSI`, tanggal hari ini s/d 7 hari ke depan dan cocok sesi), cek duplikat (satu permintaan tertunda per NIK + poli + tanggal), simpan, balas `201` dengan `kode` + status |
| GET | `/pendaftaran-online/opsi` | **publik** | poli + sesi dokter 7 hari ke depan untuk mengisi form (tanpa SIP/data internal) |
| GET | `/pendaftaran-online/{kode}` | **publik** | status + ringkasan; NIK/BPJS/no HP **disamarkan**; `404` untuk kode tak dikenal |
| GET | `/pendaftaran-online?status=&tanggal=` | PENDAFTARAN, ADMIN | daftar permintaan untuk panel petugas |
| POST | `/pendaftaran-online/{kode}/konfirmasi` | PENDAFTARAN, ADMIN | body opsional `noRm` (pasien lama) atau data pasien; bila NIK/BPJS cocok dengan pasien yang ada → pakai ulang; bila tidak → buat pasien; lalu `AntreanService.ambilNomor` dengan `jenisPasien` = `JKN` bila penjamin BPJS, selain itu `UMUM`; status → `DIKONFIRMASI`, kembalikan antrean |
| POST | `/pendaftaran-online/{kode}/tolak` | PENDAFTARAN, ADMIN | body `{alasan}`; status → `DITOLAK` |

Aturan konfirmasi:

- Hanya dari `MENUNGGU_KONFIRMASI`; `DITOLAK` → `409`. Permintaan
  `DIKONFIRMASI` yang dikonfirmasi ulang (klik ganda tanpa
  `Idempotency-Key`) → `200` dengan antrean yang sama, bukan antrean baru.
- Tanggal sudah lampau saat konfirmasi → `409` (permintaan tetap tertunda
  sampai petugas menolaknya).
- **Pencocokan pasien**: bila body membawa `noRm`, pasien itu dipakai dan
  NIK/BPJS-nya **wajib sama** dengan permintaan, selain itu `409`. Tanpa
  `noRm`: cocokkan NIK lebih dulu, lalu BPJS; bila NIK milik pasien A dan
  BPJS milik pasien B → `409` (petugas menyelesaikan manual dengan `noRm`
  atau menolak). Bila tidak ada yang cocok, pasien baru dibuat via varian
  `PasienService.tambahDalamTransaksi(em, …)`.
- **Atomisitas**: konfirmasi memakai varian `AntreanService.ambilNomor(em, …)`
  (bergaya `KunjunganService.bukaBilaBelum`) di EntityManager/transaksi milik
  `PendaftaranOnlineService`, sehingga baris permintaan dikunci
  `PESSIMISTIC_WRITE` lalu kuota sesi diperiksa dalam satu unit. Bila kuota
  penuh / jadwal tidak berlaku / pasien sudah punya antrean aktif → `409`
  dengan pesan dari `AntreanService`, dan permintaan tetap
  `MENUNGGU_KONFIRMASI`.
- Penjamin `BPJS` tanpa nomor BPJS sudah ditolak saat submit (`400`), jadi
  konfirmasi tidak pernah berakhir di pesan "Pasien JKN wajib memiliki nomor
  BPJS"; pasien lama yang cocok tetapi belum punya BPJS ditolak `409` dengan
  pesan jelas agar petugas memperbarui data pasien dulu.

### Perubahan `AuthFilter`

`PUBLIK` tetap untuk path persis (`status`, `auth/login`, `openapi.*`).
Ditambah aturan **(method, pola)** untuk:

- `POST` + `pendaftaran-online`
- `GET` + `pendaftaran-online/opsi`
- `GET` + `pendaftaran-online/{kode}` (prefix `pendaftaran-online/`, kecuali
  path daftar tanpa segmen)

Endpoint lain (termasuk `GET /pendaftaran-online` tanpa kode) tetap butuh
kredensial. `PeranFilter` tetap berlaku pada endpoint petugas.

### Penjamin di kunjungan

Saat `KunjunganService.bukaBilaBelum` membuat kunjungan:

- antrean berasal dari pendaftaran online → salin `penjamin` dan
  `nomor_polis` permintaan;
- antrean biasa → `JKN` ⇒ `BPJS`, `UMUM` ⇒ `TUNAI`.

Detail tagihan (`GET .../kunjungan/tagihan`) ikut menampilkan `penjamin` dan
`nomorPolis` sebagai konteks pembayaran. Kontrak `jenisPasien` di antrean
tidak berubah.

## Bagian 3 — UI demo

Tetap satu file `src/main/resources/web/index.html`, tanpa build.

```
header   : login petugas + link "Daftar Online" (publik) + "Dokumentasi API"

mode publik "Daftar Online" (tanpa login)
├── form: poli → sesi dokter (dari /pendaftaran-online/opsi) → tanggal,
│         nama, NIK, BPJS?, HP, jenis kelamin, tgl lahir, keluhan,
│         penjamin (+ nomor polis bila asuransi)
├── hasil: kode permintaan + status + instruksi "tunjukkan kode ini"
└── cek status: input kode → status, poli/dokter, nomor antrean bila sudah

setelah login
├── kolom kiri
│   ├── Daftar Pasien Baru / Ambil Nomor (tetap)
│   ├── Riwayat Pasien (tetap)
│   └── Jadwal Dokter (BARU): pilih dokter → tabel 7 hari (Senin–Minggu)
└── kolom kanan
    ├── Permintaan Daftar Online (BARU, PENDAFTARAN/ADMIN): daftar tertunda
    │   + tombol [Konfirmasi] [Tolak]; konfirmasi menampilkan pasien yang
    │   cocok (NIK/BPJS) atau membuat baru, lalu nomor antrean hasil
    ├── ringkasan per poli (tetap)
    └── Papan Antrean + Detail (tetap)

detail dialog Tagihan: tambah baris "Penjamin: BPJS / TUNAI / ASURANSI (no polis)"
```

Tombol konfirmasi/tolak hanya untuk PENDAFTARAN/ADMIN. Form publik tidak
menampilkan data pasien lain; semua teks server dimasukkan lewat
`textContent` seperti sekarang.

## Bagian 4 — Tes

Baru:

1. `PendaftaranOnlineTest`
   - submit publik tanpa header → `201`, kode format `ONL-`; duplikat
     tertunda → `409`;
   - `GET /{kode}` tanpa kredensial → status + NIK/BPJS tersamar;
     kode acak → `404`;
   - `GET /pendaftaran-online` tanpa kredensial → `401`;
   - konfirmasi oleh `pendaftaran` → antrean tercipta, pasien dibuat bila
     baru; NIK yang sudah terdaftar → pasien lama dipakai (jumlah pasien
     tidak bertambah);
   - konfirmasi saat kuota sesi penuh → `409`, permintaan tetap tertunda;
   - konfirmasi ulang permintaan `DIKONFIRMASI` → `200` dengan kode booking
     yang sama (bukan antrean kedua);
   - permintaan bertanggal lampau (dibuat langsung lewat repository/seed)
     dikonfirmasi → `409`;
   - body konfirmasi dengan `noRm` yang NIK/BPJS-nya tidak sesuai permintaan
     → `409`; NIK milik pasien A dan BPJS milik pasien B → `409`;
   - submit `penjamin=BPJS` tanpa nomor BPJS → `400`;
   - tolak → `DITOLAK` + alasan; konfirmasi setelah tolak → `409`;
   - DOKTER konfirmasi → `403`;
   - kunjungan dari antrean online mencatat penjamin ASURANSI + nomor polis;
     antrean biasa JKN → penjamin BPJS.
2. `MasterAdminTest`
   - ADMIN membuat dokter + jadwal + poli; PENDAFTARAN/DOKTER → `403`;
     hapus jadwal yang dipakai antrean → `409`;
   - `GET /dokter/{kode}/jadwal` memuat tujuh hari dan poli.
3. Tambahan di `MigrasiTest`: tabel `pendaftaran_online` ada; unique index
   `slot_pending` menolak dua permintaan tertunda untuk NIK/poli/tanggal yang
   sama; kolom `kunjungan.penjamin`, `kunjungan.nomor_polis`,
   `pendaftaran_online.antrean_id`.
4. Tambahan di `DemoDanDokumentasiTest`: `/` memuat "Daftar Online",
   "Jadwal Dokter", "Permintaan Daftar Online"; OpenAPI memuat
   `/pendaftaran-online`.

Disesuaikan (sengaja, disebut di ringkasan perubahan):

- `ApiIntegrationTest.daftarPoli`: 5 → 18 poli.
- `JadwalDokterTest`: pilih sesi berdasarkan kriteria (`INT` Senin,
  kuota ≤ 2 di Senin, sesi non-Senin) bukan `response[0]`.

Semua tes lama lain harus tetap hijau.

## Berkas yang disentuh

| Berkas | Perubahan |
|---|---|
| `db/migration/V6__pendaftaran_online_dan_penjamin.sql` | tabel + kolom baru |
| `service/Migrasi.java`, `service/JadwalService.java` | seed poli/dokter/jadwal baru |
| `entity/PendaftaranOnline.java` | baru |
| `entity/Antrean.java` | tidak berubah |
| `entity/Kunjungan.java` | kolom penjamin + nomor polis |
| `dto/PendaftaranOnlineRequest.java`, `dto/KonfirmasiRequest.java`, `dto/TolakRequest.java`, `dto/MasterRequest.java` | baru |
| `service/PendaftaranOnlineService.java` | baru |
| `service/PasienService.java` | cari berdasarkan NIK/BPJS; varian `tambahDalamTransaksi(em, …)` |
| `service/KunjunganService.java` | snapshot penjamin |
| `resource/PendaftaranOnlineResource.java` | baru |
| `resource/PoliResource.java`, `resource/JadwalResource.java` | CRUD admin + jadwal per dokter |
| `service/JadwalService.java`, `service/AntreanService.java` | operasi tulis master, pengecekan hapus, varian `ambilNomor(em, …)` |
| `config/AuthFilter.java` | aturan publik (method, pola) |
| `config/AppConfig.java`, `config/OpenApiConfig.java` | registrasi resource + tag |
| `web/index.html` | mode publik, panel permintaan, jadwal dokter, penjamin |
| `demo.ps1` | langkah daftar online + konfirmasi |
| `README.md` | endpoint, akun, catatan data fiktif & keterbatasan publik |
| tes baru + dua tes disesuaikan | lihat Bagian 4 |

## Risiko dan penanganan

- **AuthFilter pola publik keliru** → data pasien bocor. Penanganan: aturan
  hanya tiga kombinasi di atas; tes regresi memastikan `GET /pasien`,
  `GET /antrean`, dan `GET /pendaftaran-online` tetap `401`.
- **Konfirmasi ganda** → dua antrean. Penanganan: cek status di dalam
  transaksi dengan `PESSIMISTIC_WRITE` pada baris permintaan, ditambah
  `Idempotency-Key`.
- **Pencocokan pasien salah** (NIK sama, nama beda) → identitas tertukar.
  Penanganan: cocokkan hanya lewat NIK/BPJS (unik di skema); bila cocok,
  konfirmasi mengembalikan `noRm` dan UI menampilkan nama pasien lama untuk
  dicek petugas sebelum konfirmasi.
- **Seed baru mengubah perilaku demo/tes** → dua tes disesuaikan; sesi uji
  khusus dipertahankan.
- **Endpoint publik tanpa rate limit** → dicatat di README sebagai
  keterbatasan; item rate limiting tetap di daftar pengembangan lanjutan.
- **Database lama tidak mendapat poli baru** → hanya H2 in-memory yang
  di-seed otomatis; README menjelaskan bahwa data seed untuk database
  sungguhan disiapkan lewat skrip terpisah (di luar lingkup Tahap 1).

## Yang diserahkan ke pelaksana

- Daftar persis dokter fiktif, kuota per sesi, dan sebaran hari/jam
  (mengikuti pola situs, tidak menyalin nama).
- Nama tab/panel dan teks bantuan di UI.
- Rincian validasi pesan error (bahasa Indonesia, sesuai gaya yang ada).
- Apakah `GET /dokter/{kode}/jadwal` memakai DTO ringkas atau entitas apa
  adanya — asalkan memuat hari, jam, kuota, poli, dan dokter.
