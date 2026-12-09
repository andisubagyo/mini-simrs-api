package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import id.portofolio.simrs.service.Database;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.glassfish.grizzly.http.server.HttpServer;
import org.junit.jupiter.api.*;

/** Uji halaman demo lengkap dan dokumentasi OpenAPI/Swagger. */
class DemoDanDokumentasiTest {

    static final int PORT = 18120;
    static final String KEY = "kunci-dokumen";
    static final String BASE = "http://localhost:" + PORT;

    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    @BeforeAll
    static void mulai() {
        db = new Database(Map.of("jakarta.persistence.jdbc.url",
                "jdbc:h2:mem:testdokumen;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, KEY);
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    record Hasil(int status, String tipe, String body) {
        JsonNode json() throws Exception { return new ObjectMapper().readTree(body); }
    }

    static Hasil get(String path, boolean pakaiKey) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path));
        if (pakaiKey) b.header("X-Api-Key", KEY);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(),
                r.headers().firstValue("Content-Type").orElse(""), r.body());
    }

    @Test
    void openApiBisaDibukaTanpaKredensial() throws Exception {
        Hasil h = get("/api/openapi.json", false);
        assertEquals(200, h.status(), h.body());
        JsonNode dok = h.json();
        assertTrue(dok.has("openapi"), "harus OpenAPI 3");
        assertTrue(dok.at("/paths").has("/antrean"), "path /antrean harus terdokumentasi");
        assertTrue(dok.at("/components/securitySchemes").has("bearerAuth"));
        assertTrue(dok.at("/components/securitySchemes").has("apiKeyAuth"));
    }

    @Test
    void openApiMendokumentasikanAlurKlinis() throws Exception {
        JsonNode paths = get("/api/openapi.json", false).json().at("/paths");
        assertTrue(paths.has("/antrean/{kodeBooking}/kunjungan/resep"),
                "resep harus terdokumentasi: " + paths.fieldNames().toString());
        assertTrue(paths.has("/antrean/{kodeBooking}/kunjungan/tagihan"),
                "tagihan harus terdokumentasi");
        assertTrue(paths.has("/fhir/Patient/{noRm}"), "FHIR harus terdokumentasi");
    }

    @Test
    void halamanSwaggerTersedia() throws Exception {
        Hasil h = get("/docs/", false);
        assertEquals(200, h.status());
        assertTrue(h.tipe().startsWith("text/html"), h.tipe());
        assertTrue(h.body().contains("swagger-ui"), "halaman memuat Swagger UI");
        assertTrue(h.body().contains("/api/openapi.json"), "halaman menunjuk ke spec");
    }

    @Test
    void asetSwaggerUiDisajikanLokal() throws Exception {
        Hasil h = get("/webjars/swagger-ui/5.17.14/swagger-ui.css", false);
        assertEquals(200, h.status());
        assertTrue(h.tipe().contains("css"), h.tipe());
    }

    @Test
    void halamanDemoMemuatSemuaFiturBaru() throws Exception {
        Hasil h = get("/", false);
        assertEquals(200, h.status());
        for (String penanda : new String[] {
                "Riwayat Pasien", "Resep", "Tagihan", "FHIR", "Detail", "docs/"}) {
            assertTrue(h.body().contains(penanda), "halaman demo harus memuat " + penanda);
        }
    }

    @Test
    void halamanDemoMemuatDaftarOnlineJadwalDokterDanPanelPetugas() throws Exception {
        Hasil h = get("/", false);
        assertEquals(200, h.status());
        for (String penanda : new String[] {
                "Daftar Online", "Jadwal Dokter", "Permintaan Daftar Online", "Penjamin"}) {
            assertTrue(h.body().contains(penanda), "halaman demo harus memuat " + penanda);
        }
    }

    @Test
    void openApiMendokumentasikanPendaftaranOnline() throws Exception {
        JsonNode paths = get("/api/openapi.json", false).json().at("/paths");
        assertTrue(paths.has("/pendaftaran-online"), "pendaftaran-online harus terdokumentasi");
        assertTrue(paths.has("/pendaftaran-online/{kode}/konfirmasi"), "konfirmasi harus terdokumentasi");
    }

    @Test
    void endpointDataTetapTerkunciSetelahPathPublikDitambah() throws Exception {
        assertEquals(401, get("/api/pasien", false).status());
        assertEquals(401, get("/api/antrean", false).status());
    }

    /** Peran PERAWAT punya endpoint sendiri, jadi harus ada akun demo untuk mencobanya. */
    @Test
    void akunDemoPerawatBisaLogin() throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"username\":\"perawat\",\"password\":\"perawat123\"}"))
                .build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, r.statusCode(), r.body());
        assertEquals("PERAWAT", json.readTree(r.body()).at("/response/petugas/peran").asText());
    }
}
