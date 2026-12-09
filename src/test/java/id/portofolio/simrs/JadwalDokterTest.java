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
 * Jadwal praktik dokter: antrean harus terikat ke sesi dokter yang benar-benar
 * praktik pada hari itu, dan kuota dihitung per sesi — bukan sekadar kuota poli
 * per hari. Tanpa ini, pasien bisa mengambil nomor untuk dokter yang tidak
 * praktik, atau melebihi kapasitas sesi dokter.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class JadwalDokterTest {

    static final int PORT = 18086;
    static final String BASE = "http://localhost:" + PORT + "/api";
    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String token;
    static String rmPasien;
    static String jadwalSesi;
    static final LocalDate SENIN = LocalDate.now().with(DayOfWeek.MONDAY).isBefore(LocalDate.now())
            ? LocalDate.now().with(DayOfWeek.MONDAY).plusWeeks(1)
            : LocalDate.now().with(DayOfWeek.MONDAY);

    @BeforeAll
    static void mulai() throws Exception {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:jadwal;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, "kunci-jadwal");
        token = login("pendaftaran");
        rmPasien = daftarPasien("3509010101900077", "Pasien Jadwal");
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

    static String daftarPasien(String nik, String nama) throws Exception {
        Hasil h = kirim("POST", "/pasien", """
                {"nik":"%s","nama":"%s","jenisKelamin":"L","tanggalLahir":"1990-05-17"}
                """.formatted(nik, nama), token);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        return h.body().at("/response/noRm").asText();
    }

    static String antrean(String rm, String poli, String tanggal, String jadwal) {
        return """
            {"noRm":"%s","kodePoli":"%s","tanggal":"%s","jenisPasien":"UMUM"%s}""".formatted(
                rm, poli, tanggal,
                jadwal == null ? "" : ",\"jadwalId\":" + jadwal);
    }

    @Test @Order(1)
    void daftarDokterDanJadwal() throws Exception {
        Hasil dokter = kirim("GET", "/dokter", null, token);
        assertEquals(200, dokter.status());
        assertTrue(dokter.body().get("response").size() >= 2, "data dokter awal harus ada");

        Hasil jadwal = kirim("GET", "/jadwal?tanggal=" + SENIN, null, token);
        assertEquals(200, jadwal.status());
        assertTrue(jadwal.body().get("response").size() > 0, "harus ada jadwal pada hari Senin");
        for (JsonNode n : jadwal.body().get("response")) {
            assertEquals("SENIN", n.get("hari").asText(),
                    "nama hari ditampilkan dalam bahasa Indonesia: " + jadwal.body());
            if (n.at("/poli/kode").asText().equals("INT")) jadwalSesi = n.get("id").asText();
        }
        assertNotNull(jadwalSesi, "sesi INT hari Senin harus ada");
    }

    @Test @Order(2)
    void antreanTanpaJadwalDitolakBilaPoliPunyaJadwal() throws Exception {
        String rm = daftarPasien("3509010101900078", "Tanpa Jadwal");
        Hasil h = kirim("POST", "/antrean", antrean(rm, "INT", SENIN.toString(), null), token);
        assertEquals(400, h.status(), "poli yang punya jadwal wajib memilih sesi dokter: " + h.body());
    }

    @Test @Order(3)
    void jadwalYangTidakPraktikDiTanggalItuDitolak() throws Exception {
        // Cari jadwal hari lain, lalu coba pakai di hari Senin.
        Hasil semua = kirim("GET", "/jadwal", null, token);
        String jadwalHariLain = null;
        String poliHariLain = null;
        for (JsonNode n : semua.body().get("response")) {
            if (!n.get("hari").asText().equals("SENIN")) {
                jadwalHariLain = n.get("id").asText();
                poliHariLain = n.get("poli").get("kode").asText();
            }
        }
        assertNotNull(jadwalHariLain, "data awal harus punya jadwal selain Senin");

        String rm = daftarPasien("3509010101900079", "Salah Hari");
        Hasil h = kirim("POST", "/antrean",
                antrean(rm, poliHariLain, SENIN.toString(), jadwalHariLain), token);
        assertEquals(400, h.status(), "jadwal tidak berlaku di tanggal tersebut: " + h.body());
    }

    @Test @Order(4)
    void antreanDenganJadwalMencatatDokter() throws Exception {
        String rm = daftarPasien("3509010101900080", "Dengan Jadwal");
        Hasil h = kirim("POST", "/antrean", antrean(rm, "INT", SENIN.toString(), jadwalSesi), token);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        assertFalse(h.body().at("/response/dokter/nama").asText("").isBlank(),
                "antrean harus menyebut dokter yang akan melayani: " + h.body());
        assertEquals(jadwalSesi, h.body().at("/response/jadwalId").asText());
    }

    @Test @Order(5)
    void kuotaSesiDokterTidakBolehDilampaui() throws Exception {
        Hasil semua = kirim("GET", "/jadwal?tanggal=" + SENIN, null, token);
        JsonNode sesiKecil = null;
        for (JsonNode n : semua.body().get("response")) {
            if (n.get("kuota").asInt() <= 2) sesiKecil = n;
        }
        assertNotNull(sesiKecil, "data awal harus punya sesi berkuota kecil untuk diuji");
        assertEquals("ANA", sesiKecil.at("/poli/kode").asText(), "hanya ANA yang berkuota kecil di hari Senin");

        String kodePoli = sesiKecil.get("poli").get("kode").asText();
        String jadwalId = sesiKecil.get("id").asText();
        int kuota = sesiKecil.get("kuota").asInt();

        // Isi sesi sampai penuh, lalu satu pendaftaran lagi harus ditolak.
        for (int i = 0; i < kuota; i++) {
            String rm = daftarPasien(String.format("35090101019002%02d", i), "Uji Kuota " + i);
            Hasil h = kirim("POST", "/antrean", antrean(rm, kodePoli, SENIN.toString(), jadwalId), token);
            assertEquals(201, h.status(), "pengisian ke-" + i + ": " + h.body());
        }
        String rmLebih = daftarPasien("3509010101900999", "Uji Kuota Lebih");
        Hasil lebih = kirim("POST", "/antrean", antrean(rmLebih, kodePoli, SENIN.toString(), jadwalId), token);
        assertEquals(409, lebih.status(), "kuota sesi dokter harus ditegakkan: " + lebih.body());
        assertTrue(lebih.body().at("/metadata/message").asText().toLowerCase().contains("sesi"),
                "pesan harus menyebut kuota sesi: " + lebih.body());
    }
}
