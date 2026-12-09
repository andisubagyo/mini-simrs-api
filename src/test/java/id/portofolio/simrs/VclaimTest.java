package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import id.portofolio.simrs.config.VclaimService;
import id.portofolio.simrs.service.Database;
import id.portofolio.simrs.service.VclaimClient;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.*;

/**
 * Integrasi BPJS VClaim diuji terhadap gateway tiruan yang meniru kontrak
 * sandbox: header X-cons-id, X-timestamp, X-signature, user_key; respons
 * terenkripsi AES-256-CBC. Dengan gateway ini klien bisa dibuktikan benar
 * tanpa kredensial resmi; saat kredensial sandbox tersedia hanya base URL
 * dan kredensial yang diganti.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class VclaimTest {

    static final int PORT = 18092;
    static final int PORT_TANPA_KONFIGURASI = 18093;
    static final int PORT_GATEWAY = 18100;
    static final String BASE = "http://localhost:" + PORT + "/api";

    static final String CONS_ID = "12345";
    static final String SECRET = "rahasia-vclaim";
    static final String USER_KEY = "kunci-pengguna";

    static org.glassfish.grizzly.http.server.HttpServer server;
    static org.glassfish.grizzly.http.server.HttpServer serverTanpaKonfigurasi;
    static id.portofolio.simrs.dev.GatewayVclaimTiruan gateway;
    static Database db;
    static Database dbTanpaKonfigurasi;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String tokenPendaftaran;
    static String tokenManajemen;

    @BeforeAll
    static void mulai() throws Exception {
        gateway = id.portofolio.simrs.dev.GatewayVclaimTiruan.mulai(PORT_GATEWAY, CONS_ID, SECRET, USER_KEY);

        VclaimClient client = new VclaimClient(
                "http://localhost:" + PORT_GATEWAY, CONS_ID, SECRET, USER_KEY, Duration.ofSeconds(3));
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:vclaim;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, "kunci-vclaim", "rahasia-vclaim-jwt", new VclaimService(client));

        dbTanpaKonfigurasi = new Database(
                Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:vclaim2;DB_CLOSE_DELAY=-1"));
        serverTanpaKonfigurasi = Main.start(PORT_TANPA_KONFIGURASI, dbTanpaKonfigurasi,
                "kunci-vclaim", "rahasia-vclaim-jwt", new VclaimService(null));

        tokenPendaftaran = login(PORT, "pendaftaran", "pendaftaran123");
        tokenManajemen = login(PORT, "manajemen", "manajemen123");
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        serverTanpaKonfigurasi.shutdownNow();
        gateway.close();
        db.close();
        dbTanpaKonfigurasi.close();
    }

    record Hasil(int status, JsonNode body) { }

    static Hasil kirim(int port, String method, String path, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api" + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (token != null) b.header("Authorization", "Bearer " + token);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(), r.body().isEmpty() ? null : json.readTree(r.body()));
    }

    static String login(int port, String user, String password) throws Exception {
        return tokenUntuk(port, user, password);
    }

    static String tokenUntuk(int port, String user, String password) throws Exception {
        HttpRequest r = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(user, password)))
                .build();
        HttpResponse<String> res = http.send(r, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode(), "login " + user + " gagal: " + res.body());
        return json.readTree(res.body()).at("/response/token").asText();
    }

    @Test @Order(1)
    void gatewayTiruanMenerimaTandaTanganSah() {
        VclaimClient klien = new VclaimClient("http://localhost:" + PORT_GATEWAY,
                CONS_ID, SECRET, USER_KEY, Duration.ofSeconds(3));
        assertEquals("Budi Peserta", klien.peserta("0001234567890", LocalDate.now()).nama());
        assertTrue(gateway.terakhir().tandaTanganSah(), "gateway harus menerima X-signature HMAC-SHA256");
        assertEquals(CONS_ID, gateway.terakhir().consId());
        assertEquals(USER_KEY, gateway.terakhir().userKey());
    }

    @Test @Order(2)
    void pesertaBpjsDapatDiambilLewatApi() throws Exception {
        Hasil h = kirim(PORT, "GET", "/bpjs/peserta/0001234567890?tanggal=" + LocalDate.now(), tokenPendaftaran);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals("0001234567890", h.body().at("/response/noKartu").asText());
        assertEquals("Budi Peserta", h.body().at("/response/nama").asText());
        assertEquals("1990-05-17", h.body().at("/response/tanggalLahir").asText());
        assertEquals("L", h.body().at("/response/jenisKelamin").asText());
        assertEquals("AKTIF", h.body().at("/response/statusPeserta").asText());
    }

    @Test @Order(3)
    void klienMengirimTandaTanganYangSesuaiKontrak() throws Exception {
        VclaimClient klien = new VclaimClient("http://localhost:" + PORT_GATEWAY,
                CONS_ID, SECRET, USER_KEY, Duration.ofSeconds(3));
        VclaimClient.PesertaBpjs p = klien.peserta("0001234567890", LocalDate.of(2026, 12, 8));
        assertEquals("Budi Peserta", p.nama());
        assertTrue(gateway.terakhir().tandaTanganSah(), "header tanda tangan harus sah");
    }

    @Test @Order(4)
    void pesertaTidakDitemukanMenjadi404() throws Exception {
        Hasil h = kirim(PORT, "GET", "/bpjs/peserta/0000000000000", tokenPendaftaran);
        assertEquals(404, h.status(), String.valueOf(h.body()));
        assertTrue(h.body().at("/metadata/message").asText().toLowerCase().contains("tidak ditemukan"),
                String.valueOf(h.body()));
    }

    @Test @Order(5)
    void kredensialSalahDitolakGatewayDanDilaporkanSebagai502() throws Exception {
        VclaimClient salah = new VclaimClient("http://localhost:" + PORT_GATEWAY,
                CONS_ID, "secret-keliru", USER_KEY, Duration.ofSeconds(3));
        var e = assertThrows(id.portofolio.simrs.service.ApiException.class,
                () -> salah.peserta("0001234567890", LocalDate.now()));
        assertEquals(502, e.getStatus(), "penolakan gateway VClaim adalah masalah hulu, bukan 401 klien");
    }

    @Test @Order(6)
    void gatewayTidakBisaDihubungiMenjadi502() {
        VclaimClient mati = new VclaimClient("http://localhost:18199", CONS_ID, SECRET, USER_KEY,
                Duration.ofMillis(500));
        var e = assertThrows(id.portofolio.simrs.service.ApiException.class,
                () -> mati.peserta("0001234567890", LocalDate.now()));
        assertEquals(502, e.getStatus());
    }

    @Test @Order(7)
    void hanyaPeranPendaftaranYangBolehMemeriksaPeserta() throws Exception {
        assertEquals(403, kirim(PORT, "GET", "/bpjs/peserta/0001234567890", tokenManajemen).status());
        assertEquals(401, kirim(PORT, "GET", "/bpjs/peserta/0001234567890", null).status());
    }

    @Test @Order(8)
    void saatBpjsBelumDikonfigurasiEndpointMemberi503() throws Exception {
        String token = tokenUntuk(PORT_TANPA_KONFIGURASI, "pendaftaran", "pendaftaran123");
        Hasil h = kirim(PORT_TANPA_KONFIGURASI, "GET", "/bpjs/peserta/0001234567890", token);
        assertEquals(503, h.status(), String.valueOf(h.body()));
        assertTrue(h.body().at("/metadata/message").asText().toLowerCase().contains("belum dikonfigurasi"),
                String.valueOf(h.body()));
    }
}
