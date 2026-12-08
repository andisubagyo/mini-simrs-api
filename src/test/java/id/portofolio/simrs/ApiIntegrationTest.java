package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import id.portofolio.simrs.service.Database;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.Map;
import org.glassfish.grizzly.http.server.HttpServer;
import org.junit.jupiter.api.*;

/** Uji end-to-end: server dijalankan sungguhan, lalu diakses lewat HTTP. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ApiIntegrationTest {

    static final int PORT = 18080;
    static final String KEY = "kunci-test";
    static final String BASE = "http://localhost:" + PORT + "/api";
    static final String HARI_INI = LocalDate.now().toString();

    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String noRmBudi;
    static String kodeBooking;

    @BeforeAll
    static void mulai() {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:test;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, KEY);
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    record Hasil(int status, JsonNode body) { }

    static Hasil kirim(String method, String path, String body, boolean pakaiKey) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                                             : HttpRequest.BodyPublishers.ofString(body));
        if (pakaiKey) b.header("X-Api-Key", KEY);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(), r.body().isEmpty() ? null : json.readTree(r.body()));
    }

    static Hasil kirim(String method, String path, String body) throws Exception {
        return kirim(method, path, body, true);
    }

    static String pasienJson(String nik, String bpjs, String nama) {
        return """
            {"nik":"%s",%s"nama":"%s","jenisKelamin":"L","tanggalLahir":"1990-05-17",
             "alamat":"Jl. Kalimantan, Jember","noHp":"081234567890"}"""
            .formatted(nik, bpjs == null ? "" : "\"noBpjs\":\"" + bpjs + "\",", nama);
    }

    @Test @Order(1)
    void healthCheckTanpaKey() throws Exception {
        Hasil h = kirim("GET", "/status", null, false);
        assertEquals(200, h.status());
        assertEquals("OK", h.body().at("/metadata/message").asText());
    }

    @Test @Order(2)
    void tanpaApiKeyDitolak() throws Exception {
        assertEquals(401, kirim("GET", "/poli", null, false).status());
    }

    @Test @Order(3)
    void daftarPoli() throws Exception {
        Hasil h = kirim("GET", "/poli", null);
        assertEquals(200, h.status());
        assertEquals(5, h.body().get("response").size());
    }

    @Test @Order(4)
    void tambahPasien() throws Exception {
        Hasil h = kirim("POST", "/pasien", pasienJson("3509011705900001", "0001234567890", "Budi Santoso"));
        assertEquals(201, h.status());
        noRmBudi = h.body().at("/response/noRm").asText();
        assertEquals("RM-000001", noRmBudi);
    }

    @Test @Order(5)
    void validasiNikSalah() throws Exception {
        Hasil h = kirim("POST", "/pasien", pasienJson("123", null, "Salah"));
        assertEquals(400, h.status());
        assertTrue(h.body().at("/metadata/message").asText().contains("NIK harus 16 digit"));
    }

    @Test @Order(6)
    void nikGandaDitolak() throws Exception {
        Hasil h = kirim("POST", "/pasien", pasienJson("3509011705900001", null, "Budi Lain"));
        assertEquals(409, h.status());
    }

    @Test @Order(7)
    void cariPasien() throws Exception {
        Hasil h = kirim("GET", "/pasien?q=budi", null);
        assertEquals(1, h.body().get("response").size());
    }

    @Test @Order(8)
    void ambilAntrean() throws Exception {
        String body = """
            {"noRm":"%s","kodePoli":"INT","tanggal":"%s","jenisPasien":"JKN"}""".formatted(noRmBudi, HARI_INI);
        Hasil h = kirim("POST", "/antrean", body);
        assertEquals(201, h.status());
        assertEquals("INT-001", h.body().at("/response/nomorAntrean").asText());
        kodeBooking = h.body().at("/response/kodeBooking").asText();
    }

    @Test @Order(9)
    void antreanGandaDitolak() throws Exception {
        String body = """
            {"noRm":"%s","kodePoli":"INT","tanggal":"%s","jenisPasien":"JKN"}""".formatted(noRmBudi, HARI_INI);
        assertEquals(409, kirim("POST", "/antrean", body).status());
    }

    @Test @Order(10)
    void pasienJknTanpaBpjsDitolak() throws Exception {
        Hasil p = kirim("POST", "/pasien", pasienJson("3509014101950002", null, "Siti Aminah"));
        String rm = p.body().at("/response/noRm").asText();
        String body = """
            {"noRm":"%s","kodePoli":"ANA","tanggal":"%s","jenisPasien":"JKN"}""".formatted(rm, HARI_INI);
        assertEquals(400, kirim("POST", "/antrean", body).status());
    }

    @Test @Order(11)
    void alurStatusAntrean() throws Exception {
        String path = "/antrean/" + kodeBooking + "/status";
        // tidak boleh loncat dari MENUNGGU ke SELESAI
        assertEquals(409, kirim("PATCH", path, "{\"status\":\"SELESAI\"}").status());
        assertEquals(200, kirim("PATCH", path, "{\"status\":\"DIPANGGIL\"}").status());
        assertEquals(200, kirim("PATCH", path, "{\"status\":\"DILAYANI\"}").status());
        Hasil h = kirim("PATCH", path, "{\"status\":\"SELESAI\"}");
        assertEquals("SELESAI", h.body().at("/response/status").asText());
    }

    @Test @Order(12)
    void ringkasanDashboard() throws Exception {
        Hasil h = kirim("GET", "/antrean/ringkasan?tanggal=" + HARI_INI, null);
        JsonNode inter = null;
        for (JsonNode n : h.body().get("response")) if (n.get("kodePoli").asText().equals("INT")) inter = n;
        assertNotNull(inter);
        assertEquals(1, inter.get("selesai").asInt());
        assertEquals(29, inter.get("sisaKuota").asInt());
        assertEquals("INT-001", inter.get("antreanTerakhirDipanggil").asText());
    }

    @Test @Order(13)
    void pasienDenganRiwayatTidakBisaDihapus() throws Exception {
        assertEquals(409, kirim("DELETE", "/pasien/" + noRmBudi, null).status());
    }

    @Test @Order(14)
    void endpointTidakAda() throws Exception {
        assertEquals(404, kirim("GET", "/pasien/RM-999999", null).status());
    }

    @Test @Order(15)
    void halamanDemoBisaDibukaTanpaKey() throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:" + PORT + "/")).build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, r.statusCode());
        assertTrue(r.headers().firstValue("Content-Type").orElse("").startsWith("text/html"));
        assertTrue(r.body().contains("Papan Antrean"));
    }
}
