# Demo Mini SIMRS REST API.
# Server harus menyala lebih dulu: java -jar target/mini-simrs-api.jar
#
# Contoh:
#   powershell -ExecutionPolicy Bypass -File .\demo.ps1
#   powershell -ExecutionPolicy Bypass -File .\demo.ps1 -Port 9090
param(
    [string]$Base = 'http://localhost:8080',
    [int]$Port = 0
)
if ($Port -gt 0) { $Base = "http://localhost:$Port" }
$api = "$Base/api"

$ErrorActionPreference = 'Stop'
# Setiap kegagalan sudah dicetak (metadata.message) oleh Panggil; keluar dengan kode bukan nol.
trap { Write-Host "Demo berhenti: $($_.Exception.Message)" -ForegroundColor Red; exit 1 }

function Panggil($judul, $method, $path, $token, $body) {
    Write-Host "`n=== $judul ===" -ForegroundColor Cyan
    Write-Host "$method $path" -ForegroundColor DarkGray
    $p = @{ Method = $method; Uri = "$api$path" }
    if ($token) { $p.Headers = @{ Authorization = "Bearer $token" } }
    if ($null -ne $body) {
        # -Compress: body satu baris, aman untuk PowerShell 5.1
        $p.Body = ($body | ConvertTo-Json -Depth 6 -Compress)
        $p.ContentType = 'application/json'
    }
    try {
        $r = Invoke-RestMethod @p
        $r | ConvertTo-Json -Depth 8 | Write-Host
        return $r
    } catch {
        $pesan = $_.ErrorDetails.Message
        if (-not $pesan) { $pesan = $_.Exception.Message }
        Write-Host "GAGAL: $pesan" -ForegroundColor Red
        throw
    }
}

function Login($username, $password) {
    $r = Invoke-RestMethod -Method POST -Uri "$api/auth/login" `
        -ContentType 'application/json' `
        -Body (@{ username = $username; password = $password } | ConvertTo-Json)
    Write-Host "Masuk sebagai $($r.response.petugas.nama) ($($r.response.petugas.peran))" -ForegroundColor Green
    return $r.response.token
}

# Cari sesi dokter. Bila hari ini tidak ada, pakai tanggal terdekat yang ada sesi
# (GET /jadwal?tanggal= hanya mengembalikan sesi yang berlaku pada tanggal itu).
function CariSesi($tanggal, $token) {
    $h = @{ Authorization = "Bearer $token" }
    $jadwal = (Invoke-RestMethod -Uri "$api/jadwal?tanggal=$tanggal" -Headers $h).response
    if (@($jadwal).Count -gt 0) { return ,@($tanggal, @($jadwal)[0]) }

    for ($i = 1; $i -le 7; $i++) {
        $lain = (Get-Date).AddDays($i).ToString('yyyy-MM-dd')
        $coba = (Invoke-RestMethod -Uri "$api/jadwal?tanggal=$lain" -Headers $h).response
        if (@($coba).Count -gt 0) { return ,@($lain, @($coba)[0]) }
    }
    throw 'Tidak ada sesi dokter dalam 7 hari ke depan. Pastikan server memakai data awal.'
}

Write-Host "Demo Mini SIMRS - $Base" -ForegroundColor Cyan

$tokenPetugas = Login 'pendaftaran' 'pendaftaran123'
$tokenDokter = Login 'dokter' 'dokter123'
$tokenAdmin = Login 'admin' 'admin123'

$null = Panggil '1. Daftar poli' GET '/poli' $tokenPetugas $null

# Sesi dokter: pakai tanggal terdekat yang punya jadwal agar demo tetap jalan di hari libur.
$hariIni = (Get-Date).ToString('yyyy-MM-dd')
$hasilSesi = CariSesi $hariIni $tokenPetugas
$tanggal = $hasilSesi[0]
$sesi = $hasilSesi[1]
if ($tanggal -ne $hariIni) {
    Write-Host "Hari ini tidak ada sesi dokter; demo memakai $tanggal." -ForegroundColor Yellow
}
Write-Host "Sesi: $($sesi.dokter.nama) - $($sesi.poli.nama) ($($sesi.jam))" -ForegroundColor DarkGray

# NIK dan nomor BPJS acak supaya demo bisa diulang tanpa restart server.
$acak = Get-Random -Minimum 1000 -Maximum 9999
$pasien = @{ nik = "350901170590$acak"; noBpjs = "000123456$acak"; nama = 'Budi Santoso'
             jenisKelamin = 'L'; tanggalLahir = '1990-05-17'; alamat = 'Jember'; noHp = '081234567890' }
$p = Panggil '2. Daftar pasien baru' POST '/pasien' $tokenPetugas $pasien
$noRm = $p.response.noRm

$a = Panggil '3. Ambil antrean sesi dokter' POST '/antrean' $tokenPetugas @{
    noRm = $noRm; kodePoli = $sesi.poli.kode; jadwalId = $sesi.id
    tanggal = $tanggal; jenisPasien = 'JKN' }
$kode = $a.response.kodeBooking

$null = Panggil '4. Panggil pasien' PATCH "/antrean/$kode/status" $tokenDokter @{ status = 'DIPANGGIL' }
$null = Panggil '5. Mulai layani (kunjungan terbuka)' PATCH "/antrean/$kode/status" $tokenDokter @{ status = 'DILAYANI' }

$null = Panggil '6. Tambah resep' POST "/antrean/$kode/kunjungan/resep" $tokenDokter @{
    obat = 'Amoxicillin 500mg'; dosis = '3x1'; jumlah = 10; aturanPakai = 'sesudah makan' }

$null = Panggil '7. Tutup kunjungan (ICD-10)' PATCH "/antrean/$kode/kunjungan" $tokenDokter @{
    keluhan = 'Nyeri gigi 2 hari'; diagnosis = 'K02.9'; catatan = 'Kontrol 3 hari' }

$null = Panggil '8. Tambah biaya konsultasi' POST "/antrean/$kode/kunjungan/tagihan" $tokenPetugas @{
    keterangan = 'Konsultasi dokter'; kategori = 'KONSULTASI'; harga = 150000 }
$tagihan = Panggil '9. Lunasi tagihan' PATCH "/antrean/$kode/kunjungan/tagihan" $tokenPetugas @{ lunas = $true }

$null = Panggil '10. Riwayat pasien' GET "/pasien/$noRm/kunjungan" $tokenDokter $null
$null = Panggil '11. Data pasien dalam FHIR R4' GET "/fhir/Patient/$noRm" $tokenDokter $null
$null = Panggil '12. Jejak audit (admin)' GET '/audit?ukuran=5' $tokenAdmin $null

# --- Pendaftaran online: pasien mengajukan tanpa login, petugas mengonfirmasi ---
$opsi = (Panggil '13. Pilihan sesi pendaftaran online (publik, tanpa token)' GET '/pendaftaran-online/opsi' $null $null).response
$pilihan = @($opsi) | Where-Object { $null -ne $_.jadwalId } | Select-Object -First 1
if (-not $pilihan) { throw 'Tidak ada sesi dokter pada pilihan pendaftaran online.' }
Write-Host "Memilih: $($pilihan.namaPoli) - $($pilihan.namaDokter) ($($pilihan.tanggal) $($pilihan.jam))" -ForegroundColor DarkGray

$acak2 = Get-Random -Minimum 1000 -Maximum 9999
$online = Panggil '14. Ajukan pendaftaran online (publik, tanpa token)' POST '/pendaftaran-online' $null @{
    nama = 'Sari Demo'; nik = "350901199001$acak2"; jenisKelamin = 'P'; tanggalLahir = '1990-01-01'
    noHp = '081200001111'; kodePoli = $pilihan.kodePoli; jadwalId = $pilihan.jadwalId
    tanggal = $pilihan.tanggal; keluhan = 'Kontrol rutin'; penjamin = 'ASURANSI'; nomorPolis = "POL-$acak2" }
$kodeOnline = $online.response.kode

$null = Panggil '15. Cek status permintaan (publik, data tersamar)' GET "/pendaftaran-online/$kodeOnline" $null $null
$null = Panggil '16. Daftar permintaan menunggu (petugas)' GET '/pendaftaran-online?status=MENUNGGU_KONFIRMASI' $tokenPetugas $null
$konfirmasi = Panggil '17. Konfirmasi menjadi antrean (petugas)' POST "/pendaftaran-online/$kodeOnline/konfirmasi" $tokenPetugas @{}
Write-Host "Nomor antrean: $($konfirmasi.response.nomorAntrean) (booking $($konfirmasi.response.kodeBooking))" -ForegroundColor Green

Write-Host "`nDemo selesai. Tagihan $($tagihan.response.status), total $($tagihan.response.total)." -ForegroundColor Green
