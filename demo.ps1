# Demo Mini SIMRS REST API. Jalankan server dulu: java -jar target/mini-simrs-api.jar
$base = 'http://localhost:8080/api'
$key = @{ 'X-Api-Key' = 'rahasia-dev' }
$hariIni = Get-Date -Format 'yyyy-MM-dd'

function Invoke-Demo($judul, $method, $path, $body) {
    Write-Host "`n=== $judul ===" -ForegroundColor Cyan
    Write-Host "$method $path" -ForegroundColor DarkGray
    $p = @{ Method = $method; Uri = "$base$path"; Headers = $key }
    if ($body) { $p.Body = ($body | ConvertTo-Json); $p.ContentType = 'application/json' }
    try {
        $r = Invoke-RestMethod @p
        Write-Host ($r | ConvertTo-Json -Depth 5)
        return $r
    } catch {
        Write-Host $_.ErrorDetails.Message -ForegroundColor Yellow
    }
}

# NIK dan nomor BPJS acak supaya demo bisa diulang tanpa restart server
$acak = Get-Random -Minimum 1000 -Maximum 9999
$pasien = @{ nik = "350901170590$acak"; noBpjs = "000123456$acak"; nama = 'Budi Santoso'
             jenisKelamin = 'L'; tanggalLahir = '1990-05-17'; alamat = 'Jember'; noHp = '081234567890' }

$null = Invoke-Demo '1. Daftar poli' GET '/poli'
$p = Invoke-Demo '2. Daftar pasien baru' POST '/pasien' $pasien
if (-not $p) { Write-Host 'Gagal. Pastikan server sudah menyala.' -ForegroundColor Red; return }
$a = Invoke-Demo '3. Ambil antrean Poli Penyakit Dalam' POST '/antrean' @{
    noRm = $p.response.noRm; kodePoli = 'INT'; tanggal = $hariIni; jenisPasien = 'JKN' }
$kode = $a.response.kodeBooking
$null = Invoke-Demo '4. Panggil pasien' PATCH "/antrean/$kode/status" @{ status = 'DIPANGGIL' }
$null = Invoke-Demo '5. Ditolak: loncat status ke SELESAI' PATCH "/antrean/$kode/status" @{ status = 'SELESAI' }
$null = Invoke-Demo '6. Ditolak: NIK salah' POST '/pasien' @{ nik = '123'; nama = 'Salah' }
$null = Invoke-Demo '7. Ringkasan dashboard' GET "/antrean/ringkasan?tanggal=$hariIni"
