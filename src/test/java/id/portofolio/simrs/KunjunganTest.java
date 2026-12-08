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

/**
 * Kunjungan (encounter) adalah jembatan dari antrean ke layanan klinis.
 * Antrean yang berstatus DILAYANI membuka kunjungan; kunjungan selesai
 * menutup antrean. Tanpa ini, catatan klinis tidak punya "tempat menempel".
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class KunjunganTest {

    static final int PORT = 18087;
    static final String BASE = "http://localhost:" + PORT + "/api";
    static final String HARI_INI = LocalDate.now().toString();

    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String tokenDokter;
    static String tokenPendaftaran;
    static String noRm;
    static String kodeBooking;

    @BeforeAll
    static void mulai() throws Exception {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:kunjungan;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, "kunci-kunjungan");
        tokenPendaftaran = login("pendaftaran");
        tokenDokter = login("dokter");

        noRm = kirim("POST", "/pasien", """
                {"nik":"3509010101900090","nama":"Pasien Kunjungan","jenisKelamin":"P",
                 "tanggalLahir":"1985-03-02"}""", tokenPendaftaran)
                .body().at("/response/noRm").asText();

        Hasil a = kirim("POST", "/antrean", """
                {"noRm":"%s","kodePoli":"UMU","tanggal":"%s","jenisPasien":"UMUM"}"""
                .formatted(noRm, HARI_INI), tokenPendaftaran);
        assertEquals(201, a.status(), String.valueOf(a.body()));
        kodeBooking = a.body().at("/response/kodeBooking").asText();
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    record Hasil(int status, JsonNode body) { }

    static Hasil kirim(String method, String path, String body, String token) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                                             : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) b.header("Authorization", "Bearer " + token);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(), r.body().isEmpty() ? null : json.readTree(r.body()));
    }

    static String login(String user) throws Exception {
        Hasil h = kirim("POST", "/auth/login",
                "{\"username\":\"%s\",\"password\":\"%s123\"}".formatted(user, user), null);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        return h.body().at("/response/token").asText();
    }

    static String status(String kode, String tujuan, String token) throws Exception {
        return kirim("PATCH", "/antrean/" + kode + "/status",
                "{\"status\":\"" + tujuan + "\"}", token).body().at("/response/status").asText();
    }

    @Test @Order(1)
    void kunjunganBelumAdaSebelumPasienDilayani() throws Exception {
        Hasil h = kirim("GET", "/antrean/" + kodeBooking + "/kunjungan", null, tokenDokter);
        assertEquals(404, h.status(), "belum dilayani berarti belum ada kunjungan");
    }

    @Test @Order(2)
    void dilayaniMembukaKunjungan() throws Exception {
        assertEquals("DIPANGGIL", status(kodeBooking, "DIPANGGIL", tokenDokter));
        assertEquals("DILAYANI", status(kodeBooking, "DILAYANI", tokenDokter));

        Hasil h = kirim("GET", "/antrean/" + kodeBooking + "/kunjungan", null, tokenDokter);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals("BERLANGSUNG", h.body().at("/response/status").asText());
        assertEquals(noRm, h.body().at("/response/pasien/noRm").asText());
        assertNotNull(h.body().at("/response/mulai").asText(null));
        assertNull(h.body().at("/response/selesai").asText(null));
    }

    @Test @Order(3)
    void menutupKunjunganIkutMenyelesaikanAntrean() throws Exception {
        Hasil h = kirim("PATCH", "/antrean/" + kodeBooking + "/kunjungan",
                "{\"keluhan\":\"Demam 3 hari\",\"diagnosis\":\"A91\",\"catatan\":\"Istirahat 3 hari\"}",
                tokenDokter);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals("SELESAI", h.body().at("/response/status").asText());
        assertEquals("A91", h.body().at("/response/diagnosis").asText());

        Hasil antrean = kirim("GET", "/antrean/" + kodeBooking, null, tokenDokter);
        assertEquals("SELESAI", antrean.body().at("/response/status").asText(),
                "menutup kunjungan harus menutup antrean yang bersangkutan");
    }

    @Test @Order(4)
    void kunjunganSelesaiTidakBisaDiubahLagi() throws Exception {
        Hasil h = kirim("PATCH", "/antrean/" + kodeBooking + "/kunjungan",
                "{\"keluhan\":\"Ubah lagi\"}", tokenDokter);
        assertEquals(409, h.status());
    }

    @Test @Order(5)
    void hanyaPeranKlinisYangBolehMenutupKunjungan() throws Exception {
        String rm = kirim("POST", "/pasien", """
                {"nik":"3509010101900091","nama":"Pasien Kedua","jenisKelamin":"L",
                 "tanggalLahir":"1988-01-01"}""", tokenPendaftaran).body().at("/response/noRm").asText();
        String kode = kirim("POST", "/antrean", """
                {"noRm":"%s","kodePoli":"UMU","tanggal":"%s","jenisPasien":"UMUM"}"""
                .formatted(rm, HARI_INI), tokenPendaftaran).body().at("/response/kodeBooking").asText();
        status(kode, "DIPANGGIL", tokenDokter);
        status(kode, "DILAYANI", tokenDokter);

        assertEquals(403, kirim("PATCH", "/antrean/" + kode + "/kunjungan",
                "{\"keluhan\":\"Coba\"}", tokenPendaftaran).status(),
                "pendaftaran tidak boleh mengisi catatan klinis");
    }

    @Test @Order(6)
    void diagnosisWajibBerformatKodeIcd10() throws Exception {
        String rm = kirim("POST", "/pasien", """
                {"nik":"3509010101900092","nama":"Pasien Ketiga","jenisKelamin":"P",
                 "tanggalLahir":"1979-07-07"}""", tokenPendaftaran).body().at("/response/noRm").asText();
        String kode = kirim("POST", "/antrean", """
                {"noRm":"%s","kodePoli":"UMU","tanggal":"%s","jenisPasien":"UMUM"}"""
                .formatted(rm, HARI_INI), tokenPendaftaran).body().at("/response/kodeBooking").asText();
        status(kode, "DIPANGGIL", tokenDokter);
        status(kode, "DILAYANI", tokenDokter);

        Hasil h = kirim("PATCH", "/antrean/" + kode + "/kunjungan",
                "{\"keluhan\":\"Batuk\",\"diagnosis\":\"bukan kode\"}", tokenDokter);
        assertEquals(400, h.status(), "diagnosis harus berupa kode ICD-10: " + h.body());
    }

    @Test @Order(7)
    void riwayatKunjunganPasienBisaDilihat() throws Exception {
        Hasil h = kirim("GET", "/pasien/" + noRm + "/kunjungan", null, tokenDokter);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals(1, h.body().get("response").size());
        assertEquals("A91", h.body().at("/response/0/diagnosis").asText());
    }
}
