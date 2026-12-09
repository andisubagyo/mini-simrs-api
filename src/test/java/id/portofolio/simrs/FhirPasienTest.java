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

/**
 * Interoperabilitas SATUSEHAT: data pasien dapat diambil sebagai resource
 * FHIR R4 {@code Patient}. FHIR memakai istilah dan struktur standar, sehingga
 * pemetaan yang benar di sini menjadi dasar pengiriman ke SATUSEHAT.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FhirPasienTest {

    static final int PORT = 18090;
    static final String BASE = "http://localhost:" + PORT;

    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String tokenPendaftaran;
    static String tokenManajemen;

    @BeforeAll
    static void mulai() throws Exception {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:fhir;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, "kunci-fhir");
        tokenPendaftaran = login("pendaftaran", "pendaftaran123");
        tokenManajemen = login("manajemen", "manajemen123");

        Hasil h = kirim("POST", "/api/pasien", """
                {"nik":"3509010101900077","noBpjs":"0007778889991","nama":"Budi FHIR",
                 "jenisKelamin":"L","tanggalLahir":"1990-05-17","alamat":"Jl. Kalimantan, Jember",
                 "noHp":"081234567890"}""", tokenPendaftaran);
        assertEquals(201, h.status(), String.valueOf(h.body()));
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    record Hasil(int status, JsonNode body, String contentType) { }

    static Hasil kirim(String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                                             : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) b.header("Authorization", "Bearer " + token);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(), r.body().isEmpty() ? null : json.readTree(r.body()),
                r.headers().firstValue("Content-Type").orElse(""));
    }

    static String login(String user, String password) throws Exception {
        Hasil h = kirim("POST", "/api/auth/login",
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(user, password), null);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        return h.body().at("/response/token").asText();
    }

    @Test @Order(1)
    void pasienDapatDiambilSebagaiResourceFhir() throws Exception {
        Hasil h = kirim("GET", "/api/fhir/Patient/RM-000001", null, tokenPendaftaran);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertTrue(h.contentType().startsWith("application/fhir+json"),
                "FHIR memakai application/fhir+json, bukan application/json: " + h.contentType());

        JsonNode p = h.body();
        assertEquals("Patient", p.at("/resourceType").asText());
        assertEquals("RM-000001", p.at("/id").asText());
        assertEquals("Budi FHIR", p.at("/name/0/text").asText());
        assertEquals("male", p.at("/gender").asText(), "FHIR memakai male/female/other/unknown");
        assertEquals("1990-05-17", p.at("/birthDate").asText());
        assertEquals("Jl. Kalimantan, Jember", p.at("/address/0/text").asText());
        assertEquals("081234567890", p.at("/telecom/0/value").asText());
    }

    @Test @Order(2)
    void pengenalMemakaiSistemNikDanBpjs() throws Exception {
        JsonNode p = kirim("GET", "/api/fhir/Patient/RM-000001", null, tokenPendaftaran).body();
        JsonNode identifiers = p.get("identifier");
        assertEquals(2, identifiers.size(), "NIK dan nomor BPJS masing-masing satu identifier: " + identifiers);

        String sistemNik = null, nilaiNik = null, sistemBpjs = null, nilaiBpjs = null;
        for (JsonNode i : identifiers) {
            if (i.get("system").asText().contains("nik")) { sistemNik = i.get("system").asText(); nilaiNik = i.get("value").asText(); }
            if (i.get("system").asText().contains("bpjs")) { sistemBpjs = i.get("system").asText(); nilaiBpjs = i.get("value").asText(); }
        }
        assertNotNull(sistemNik, "identifier NIK harus memakai system resmi");
        assertEquals("3509010101900077", nilaiNik);
        assertNotNull(sistemBpjs);
        assertEquals("0007778889991", nilaiBpjs);
    }

    @Test @Order(3)
    void pasienTidakAdaMenghasilkanOperationOutcomeFhir() throws Exception {
        Hasil h = kirim("GET", "/api/fhir/Patient/RM-999999", null, tokenPendaftaran);
        assertEquals(404, h.status());
        assertEquals("OperationOutcome", h.body().at("/resourceType").asText(),
                "error FHIR sebaiknya berbentuk OperationOutcome: " + h.body());
        assertEquals("error", h.body().at("/issue/0/severity").asText());
    }

    @Test @Order(4)
    void pencarianPasienMengembalikanBundleFhir() throws Exception {
        Hasil h = kirim("GET", "/api/fhir/Patient?nama=Budi", null, tokenPendaftaran);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals("Bundle", h.body().at("/resourceType").asText());
        assertEquals("searchset", h.body().at("/type").asText());
        assertEquals(1, h.body().at("/total").asInt());
        assertEquals("Patient", h.body().at("/entry/0/resource/resourceType").asText());
    }

    @Test @Order(5)
    void fhirIkutMenghormatiHakAksesPii() throws Exception {
        // Manajemen tanpa hak PII tidak boleh mengambil data identitas mentah lewat jalur FHIR.
        assertEquals(403, kirim("GET", "/api/fhir/Patient/RM-000001", null, tokenManajemen).status());
    }

    @Test @Order(6)
    void fhirTetapButuhAutentikasi() throws Exception {
        assertEquals(401, kirim("GET", "/api/fhir/Patient/RM-000001", null, null).status());
    }
}
