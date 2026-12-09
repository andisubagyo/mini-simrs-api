package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import id.portofolio.simrs.service.Database;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;
import org.glassfish.grizzly.http.server.HttpServer;
import org.junit.jupiter.api.*;

/**
 * Pendaftaran online: pasien mengajukan tanpa login, petugas mengonfirmasi (jadi antrean)
 * atau menolak. Menguji juga lima mode gagal yang paling mungkin menggigit pengguna.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PendaftaranOnlineTest {

    static final int PORT = 18095;
    static final String BASE = "http://localhost:" + PORT + "/api";
    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String pendaftaran, dokter, admin;
    static final LocalDate HARI_INI = LocalDate.now();
    static final LocalDate BESOK = HARI_INI.plusDays(1);
    /** Senin terdekat (hari ini bila Senin) — selalu 0..6 hari ke depan. */
    static final LocalDate SENIN = HARI_INI.with(DayOfWeek.MONDAY).isBefore(HARI_INI)
            ? HARI_INI.with(DayOfWeek.MONDAY).plusWeeks(1)
            : HARI_INI.with(DayOfWeek.MONDAY);

    static String kodeUtama;       // permintaan valid pertama
    static String kodeKonfirmasi;  // permintaan yang dikonfirmasi
    static String kodeBooking;

    @BeforeAll
    static void mulai() throws Exception {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:daftaronline;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, "kunci-online");
        pendaftaran = login("pendaftaran");
        dokter = login("dokter");
        admin = login("admin");
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    record Hasil(int status, JsonNode body) { }

    static Hasil kirim(String method, String path, String body, String bearer) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                                             : HttpRequest.BodyPublishers.ofString(body));
        if (bearer != null) b.header("Authorization", "Bearer " + bearer);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(), r.body().isEmpty() ? null : json.readTree(r.body()));
    }

    static String login(String user) throws Exception {
        Hasil h = kirim("POST", "/auth/login",
                "{\"username\":\"%s\",\"password\":\"%s123\"}".formatted(user, user), null);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        return h.body().at("/response/token").asText();
    }

    static String pesan(Hasil h) {
        return h.body().at("/metadata/message").asText().toLowerCase();
    }

    /** Body pengajuan; field opsional null dihilangkan. */
    static String online(String nik, String poli, Object jadwalId, LocalDate tanggal,
                         String penjamin, String noBpjs, String nomorPolis) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"nama\":\"Pasien Online ").append(nik.substring(12)).append("\",");
        sb.append("\"nik\":\"").append(nik).append("\",");
        if (noBpjs != null) sb.append("\"noBpjs\":\"").append(noBpjs).append("\",");
        sb.append("\"noHp\":\"081234567890\",");
        sb.append("\"jenisKelamin\":\"P\",\"tanggalLahir\":\"1992-03-04\",");
        sb.append("\"kodePoli\":\"").append(poli).append("\",");
        if (jadwalId != null) sb.append("\"jadwalId\":").append(jadwalId).append(",");
        sb.append("\"tanggal\":\"").append(tanggal).append("\",");
        sb.append("\"keluhan\":\"Batuk berdahak\",");
        if (nomorPolis != null) sb.append("\"nomorPolis\":\"").append(nomorPolis).append("\",");
        sb.append("\"penjamin\":\"").append(penjamin).append("\"}");
        return sb.toString();
    }

    static String ajukan(String nik, String poli, LocalDate tanggal, String penjamin) throws Exception {
        Hasil h = kirim("POST", "/pendaftaran-online",
                online(nik, poli, null, tanggal, penjamin,
                        penjamin.equals("BPJS") ? "0" + nik.substring(4) : null,
                        penjamin.equals("ASURANSI") ? "POL-" + nik.substring(10) : null), null);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        return h.body().at("/response/kode").asText();
    }

    static String pasien(String nik, String bpjs, String nama) throws Exception {
        Hasil h = kirim("POST", "/pasien", """
                {"nik":"%s",%s"nama":"%s","jenisKelamin":"L","tanggalLahir":"1990-05-17"}"""
                .formatted(nik, bpjs == null ? "" : "\"noBpjs\":\"" + bpjs + "\",", nama), pendaftaran);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        return h.body().at("/response/noRm").asText();
    }

    static String sesi(String poli, LocalDate tanggal, int kuotaMaks) throws Exception {
        Hasil h = kirim("GET", "/jadwal?tanggal=" + tanggal, null, pendaftaran);
        for (JsonNode n : h.body().get("response")) {
            if (n.at("/poli/kode").asText().equals(poli) && n.get("kuota").asInt() <= kuotaMaks) {
                return n.get("id").asText();
            }
        }
        fail("sesi " + poli + " tidak ditemukan pada " + tanggal);
        return null;
    }

    // ---- Task 5: ajukan dan cek -------------------------------------------

    @Test @Order(1)
    void ajukanTanpaKredensialMenghasilkanKodeMenunggu() throws Exception {
        Hasil h = kirim("POST", "/pendaftaran-online",
                online("3509011111900001", "UMU", null, BESOK, "BPJS", "0001111222233", null), null);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        kodeUtama = h.body().at("/response/kode").asText();
        assertTrue(kodeUtama.startsWith("ONL-"), kodeUtama);
        assertTrue(kodeUtama.matches("ONL-[0-9]{6}-[A-F0-9]{8}"),
                "kode publik harus sulit ditebak (8 heksadesimal acak): " + kodeUtama);
        assertEquals("MENUNGGU_KONFIRMASI", h.body().at("/response/status").asText());
        String mentah = h.body().toString();
        assertFalse(mentah.contains("3509011111900001"), "NIK tidak boleh tampil utuh: " + mentah);
        assertFalse(mentah.contains("0001111222233"), "BPJS tidak boleh tampil utuh: " + mentah);
        assertFalse(mentah.contains("081234567890"), "HP tidak boleh tampil utuh: " + mentah);
    }

    @Test @Order(2)
    void permintaanTertundaGandaDitolak() throws Exception {
        Hasil h = kirim("POST", "/pendaftaran-online",
                online("3509011111900001", "UMU", null, BESOK, "TUNAI", null, null), null);
        assertEquals(409, h.status(), String.valueOf(h.body()));
        assertTrue(pesan(h).contains("sudah ada permintaan"), pesan(h));
    }

    @Test @Order(3)
    void tanggalDiluarTujuhHariDitolak() throws Exception {
        Hasil kemarin = kirim("POST", "/pendaftaran-online",
                online("3509011111900002", "UMU", null, HARI_INI.minusDays(1), "TUNAI", null, null), null);
        assertEquals(400, kemarin.status(), String.valueOf(kemarin.body()));
        assertTrue(pesan(kemarin).contains("7 hari"), pesan(kemarin));
        Hasil jauh = kirim("POST", "/pendaftaran-online",
                online("3509011111900002", "UMU", null, HARI_INI.plusDays(8), "TUNAI", null, null), null);
        assertEquals(400, jauh.status(), String.valueOf(jauh.body()));
        assertTrue(pesan(jauh).contains("7 hari"), pesan(jauh));
    }

    @Test @Order(4)
    void penjaminMewajibkanNomorPendukung() throws Exception {
        Hasil bpjs = kirim("POST", "/pendaftaran-online",
                online("3509011111900003", "UMU", null, BESOK, "BPJS", null, null), null);
        assertEquals(400, bpjs.status(), String.valueOf(bpjs.body()));
        assertTrue(pesan(bpjs).contains("bpjs"), pesan(bpjs));
        Hasil asuransi = kirim("POST", "/pendaftaran-online",
                online("3509011111900003", "UMU", null, BESOK, "ASURANSI", null, null), null);
        assertEquals(400, asuransi.status(), String.valueOf(asuransi.body()));
        assertTrue(pesan(asuransi).contains("polis"), pesan(asuransi));
    }

    @Test @Order(5)
    void jadwalHarusMilikPoliDanBerlakuDiTanggalItu() throws Exception {
        String jadwalInt = sesi("INT", SENIN, 100);
        // jadwal INT dipakai untuk poli UMU -> bukan milik poli itu
        Hasil salahPoli = kirim("POST", "/pendaftaran-online",
                online("3509011111900004", "UMU", jadwalInt, SENIN, "TUNAI", null, null), null);
        assertEquals(400, salahPoli.status(), String.valueOf(salahPoli.body()));
        // jadwal INT hari Senin dipakai di hari Selasa
        Hasil salahHari = kirim("POST", "/pendaftaran-online",
                online("3509011111900004", "INT", jadwalInt, SENIN.plusDays(1), "TUNAI", null, null), null);
        assertEquals(400, salahHari.status(), String.valueOf(salahHari.body()));
    }

    @Test @Order(6)
    void cekStatusPublikTersamarkan() throws Exception {
        Hasil h = kirim("GET", "/pendaftaran-online/" + kodeUtama, null, null);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        JsonNode r = h.body().get("response");
        assertEquals(kodeUtama, r.get("kode").asText());
        assertEquals("MENUNGGU_KONFIRMASI", r.get("status").asText());
        for (String f : new String[] {"nik", "noBpjs", "noHp"}) {
            assertTrue(r.get(f).asText().contains("*"), f + " harus tersamar: " + r);
        }
        assertEquals(404, kirim("GET", "/pendaftaran-online/ONL-TIDAKADA", null, null).status());
    }

    @Test @Order(7)
    void daftarHanyaUntukPetugas() throws Exception {
        assertEquals(401, kirim("GET", "/pendaftaran-online", null, null).status());
        assertEquals(401, kirim("GET", "/pasien", null, null).status());
        assertEquals(401, kirim("GET", "/antrean?tanggal=" + BESOK, null, null).status());
        assertEquals(403, kirim("GET", "/pendaftaran-online", null, dokter).status());
        Hasil h = kirim("GET", "/pendaftaran-online?status=MENUNGGU_KONFIRMASI", null, pendaftaran);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        boolean ada = false;
        for (JsonNode n : h.body().get("response")) if (n.get("kode").asText().equals(kodeUtama)) ada = true;
        assertTrue(ada, "permintaan menunggu harus ada di daftar petugas");
    }

    @Test @Order(8)
    void opsiJadwalPublikTanpaDataInternal() throws Exception {
        Hasil h = kirim("GET", "/pendaftaran-online/opsi", null, null);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        JsonNode opsi = h.body().get("response");
        assertTrue(opsi.size() > 5, "opsi tujuh hari ke depan harus berisi sesi: " + opsi.size());
        assertFalse(h.body().toString().contains("noSip"), "SIP tidak boleh bocor ke publik");
        boolean adaDokter = false;
        for (JsonNode n : opsi) if (!n.path("namaDokter").asText("").isBlank()) adaDokter = true;
        assertTrue(adaDokter, "opsi harus memuat sesi dokter");
    }

    // ---- Task 6: konfirmasi dan tolak ---------------------------------------

    @Test @Order(10)
    void konfirmasiMembuatPasienDanAntrean() throws Exception {
        kodeKonfirmasi = ajukan("3509011111900010", "UMU", BESOK, "TUNAI");
        assertEquals(403, kirim("POST", "/pendaftaran-online/" + kodeKonfirmasi + "/konfirmasi",
                "{}", dokter).status(), "DOKTER tidak boleh mengonfirmasi");
        Hasil h = kirim("POST", "/pendaftaran-online/" + kodeKonfirmasi + "/konfirmasi", "{}", pendaftaran);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        kodeBooking = h.body().at("/response/kodeBooking").asText();
        assertFalse(kodeBooking.isBlank());
        assertEquals("UMUM", h.body().at("/response/jenisPasien").asText());

        Hasil cek = kirim("GET", "/pendaftaran-online/" + kodeKonfirmasi, null, null);
        assertEquals("DIKONFIRMASI", cek.body().at("/response/status").asText());
        assertFalse(cek.body().at("/response/nomorAntrean").asText("").isBlank());
    }

    @Test @Order(11)
    void konfirmasiUlangMengembalikanAntreanSama() throws Exception {
        Hasil h = kirim("POST", "/pendaftaran-online/" + kodeKonfirmasi + "/konfirmasi", "{}", pendaftaran);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals(kodeBooking, h.body().at("/response/kodeBooking").asText());
        Hasil daftar = kirim("GET", "/antrean?tanggal=" + BESOK + "&poli=UMU", null, pendaftaran);
        int sama = 0;
        for (JsonNode n : daftar.body().get("response")) {
            if (n.get("kodeBooking").asText().equals(kodeBooking)) sama++;
        }
        assertEquals(1, sama, "tidak boleh ada antrean kedua");
    }

    @Test @Order(12)
    void nikTerdaftarMemakaiPasienLama() throws Exception {
        String rm = pasien("3509011111900020", null, "Pasien Lama");
        String kode = ajukan("3509011111900020", "UMU", BESOK, "TUNAI");
        Hasil h = kirim("POST", "/pendaftaran-online/" + kode + "/konfirmasi", "{}", pendaftaran);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        assertEquals(rm, h.body().at("/response/pasien/noRm").asText());
        Hasil cari = kirim("GET", "/pasien?q=3509011111900020", null, admin);
        assertEquals(1, cari.body().get("response").size(), "tidak boleh membuat pasien kedua");
    }

    @Test @Order(13)
    void noRmMilikPasienLainDitolak() throws Exception {
        String rmLain = pasien("3509011111900030", null, "Pasien Orang Lain");
        String kode = ajukan("3509011111900031", "UMU", BESOK, "TUNAI");
        Hasil h = kirim("POST", "/pendaftaran-online/" + kode + "/konfirmasi",
                "{\"noRm\":\"" + rmLain + "\"}", pendaftaran);
        assertEquals(409, h.status(), String.valueOf(h.body()));
    }

    @Test @Order(14)
    void nikPasienADanBpjsPasienBDitolak() throws Exception {
        pasien("3509011111900040", null, "Pasien A");
        pasien("3509011111900041", "0004444555566", "Pasien B");
        Hasil aj = kirim("POST", "/pendaftaran-online",
                online("3509011111900040", "UMU", null, BESOK, "BPJS", "0004444555566", null), null);
        assertEquals(201, aj.status(), String.valueOf(aj.body()));
        Hasil h = kirim("POST", "/pendaftaran-online/" + aj.body().at("/response/kode").asText() + "/konfirmasi",
                "{}", pendaftaran);
        assertEquals(409, h.status(), "tidak boleh menempel ke pasien yang salah: " + h.body());
    }

    @Test @Order(15)
    void kuotaSesiPenuhMembiarkanPermintaanTertunda() throws Exception {
        String ana = sesi("ANA", SENIN, 2);
        for (int i = 0; i < 2; i++) {
            String rm = pasien("35090111119000" + (50 + i), null, "Pengisi Kuota " + i);
            Hasil a = kirim("POST", "/antrean", """
                    {"noRm":"%s","kodePoli":"ANA","tanggal":"%s","jenisPasien":"UMUM","jadwalId":%s}"""
                    .formatted(rm, SENIN, ana), pendaftaran);
            assertEquals(201, a.status(), String.valueOf(a.body()));
        }
        Hasil aj = kirim("POST", "/pendaftaran-online",
                online("3509011111900060", "ANA", ana, SENIN, "TUNAI", null, null), null);
        assertEquals(201, aj.status(), String.valueOf(aj.body()));
        String kode = aj.body().at("/response/kode").asText();
        Hasil h = kirim("POST", "/pendaftaran-online/" + kode + "/konfirmasi", "{}", pendaftaran);
        assertEquals(409, h.status(), String.valueOf(h.body()));
        assertEquals("MENUNGGU_KONFIRMASI",
                kirim("GET", "/pendaftaran-online/" + kode, null, null).body().at("/response/status").asText(),
                "gagal konfirmasi harus rollback utuh");
        Hasil cari = kirim("GET", "/pasien?q=3509011111900060", null, admin);
        assertEquals(0, cari.body().get("response").size(), "pasien tidak boleh terbuat bila antrean gagal");
    }

    @Test @Order(16)
    void tanggalLampauTidakMenjadiAntrean() throws Exception {
        String kode = ajukan("3509011111900070", "UMU", HARI_INI, "TUNAI");
        db.tx(em -> em.createQuery("update PendaftaranOnline p set p.tanggal = :t where p.kode = :k")
                .setParameter("t", HARI_INI.minusDays(2)).setParameter("k", kode).executeUpdate());
        Hasil h = kirim("POST", "/pendaftaran-online/" + kode + "/konfirmasi", "{}", pendaftaran);
        assertEquals(409, h.status(), String.valueOf(h.body()));
        assertTrue(pesan(h).contains("lewat"), pesan(h));
    }

    @Test @Order(17)
    void tolakMenyimpanAlasanDanMengunciPermintaan() throws Exception {
        String kode = ajukan("3509011111900080", "UMU", BESOK, "TUNAI");
        assertEquals(400, kirim("POST", "/pendaftaran-online/" + kode + "/tolak", "{}", pendaftaran).status(),
                "alasan wajib");
        Hasil h = kirim("POST", "/pendaftaran-online/" + kode + "/tolak",
                "{\"alasan\":\"Dokter berhalangan\"}", pendaftaran);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        Hasil cek = kirim("GET", "/pendaftaran-online/" + kode, null, null);
        assertEquals("DITOLAK", cek.body().at("/response/status").asText());
        assertEquals("Dokter berhalangan", cek.body().at("/response/alasanTolak").asText());
        assertEquals(409, kirim("POST", "/pendaftaran-online/" + kode + "/konfirmasi", "{}", pendaftaran).status());
        assertEquals(409, kirim("POST", "/pendaftaran-online/" + kode + "/tolak",
                "{\"alasan\":\"lagi\"}", pendaftaran).status());
        // NIK yang sama boleh mengajukan lagi setelah ditolak
        ajukan("3509011111900080", "UMU", BESOK, "TUNAI");
        assertEquals(404, kirim("POST", "/pendaftaran-online/ONL-TIDAKADA/konfirmasi", "{}", pendaftaran).status());
    }

    @Test @Order(18)
    void penjaminOnlineTerbawaKeKunjungan() throws Exception {
        String kode = ajukan("3509011111900090", "UMU", BESOK, "ASURANSI");
        Hasil k = kirim("POST", "/pendaftaran-online/" + kode + "/konfirmasi", "{}", pendaftaran);
        assertEquals(201, k.status(), String.valueOf(k.body()));
        String kb = k.body().at("/response/kodeBooking").asText();
        for (String s : new String[] {"DIPANGGIL", "DILAYANI"}) {
            assertEquals(200, kirim("PATCH", "/antrean/" + kb + "/status",
                    "{\"status\":\"" + s + "\"}", dokter).status());
        }
        Hasil kj = kirim("GET", "/antrean/" + kb + "/kunjungan", null, dokter);
        assertEquals("ASURANSI", kj.body().at("/response/penjamin").asText(), String.valueOf(kj.body()));
        assertEquals("POL-" + "3509011111900090".substring(10), kj.body().at("/response/nomorPolis").asText());
    }

    @Test @Order(19)
    void penjaminBpjsMenjadiAntreanJkn() throws Exception {
        String kode = ajukan("3509011111900091", "UMU", BESOK, "BPJS");
        Hasil k = kirim("POST", "/pendaftaran-online/" + kode + "/konfirmasi", "{}", pendaftaran);
        assertEquals(201, k.status(), String.valueOf(k.body()));
        assertEquals("JKN", k.body().at("/response/jenisPasien").asText());
    }

    @Test @Order(20)
    void antreanJknBiasaMembukaKunjunganDenganPenjaminBpjs() throws Exception {
        String rm = pasien("3509011111900092", "0009292929292", "Pasien JKN Biasa");
        Hasil a = kirim("POST", "/antrean", """
                {"noRm":"%s","kodePoli":"UMU","tanggal":"%s","jenisPasien":"JKN"}"""
                .formatted(rm, BESOK), pendaftaran);
        assertEquals(201, a.status(), String.valueOf(a.body()));
        String kb = a.body().at("/response/kodeBooking").asText();
        for (String s : new String[] {"DIPANGGIL", "DILAYANI"}) {
            assertEquals(200, kirim("PATCH", "/antrean/" + kb + "/status",
                    "{\"status\":\"" + s + "\"}", dokter).status());
        }
        Hasil kj = kirim("GET", "/antrean/" + kb + "/kunjungan", null, dokter);
        assertEquals("BPJS", kj.body().at("/response/penjamin").asText(), String.valueOf(kj.body()));
    }

    @Test @Order(21)
    void jadwalDenganPermintaanTertundaTidakBolehDihapus() throws Exception {
        assertEquals(201, kirim("POST", "/poli",
                "{\"kode\":\"ZZP\",\"nama\":\"Poli Tertunda\",\"kuotaHarian\":10}", admin).status());
        assertEquals(201, kirim("POST", "/dokter",
                "{\"kodeDokter\":\"D910\",\"nama\":\"dr. Tertunda\",\"spesialisasi\":\"Uji\",\"noSip\":\"S\"}", admin).status());
        Hasil j = kirim("POST", "/jadwal", """
                {"kodeDokter":"D910","poliKode":"ZZP","hari":"%s","jamMulai":"09:00","jamSelesai":"11:00","kuota":5}"""
                .formatted(BESOK.getDayOfWeek()), admin);
        assertEquals(201, j.status(), String.valueOf(j.body()));
        String id = j.body().at("/response/id").asText();
        Hasil aj = kirim("POST", "/pendaftaran-online",
                online("3509011111900100", "ZZP", id, BESOK, "TUNAI", null, null), null);
        assertEquals(201, aj.status(), String.valueOf(aj.body()));
        Hasil del = kirim("DELETE", "/jadwal/" + id, null, admin);
        assertEquals(409, del.status(), String.valueOf(del.body()));
        assertTrue(pesan(del).contains("permintaan daftar online"), pesan(del));
        Hasil delPoli = kirim("DELETE", "/poli/ZZP", null, admin);
        assertEquals(409, delPoli.status(), "poli dengan permintaan online tidak boleh 500: " + delPoli.body());
    }
}
