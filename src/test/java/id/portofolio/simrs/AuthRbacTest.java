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
 * Uji autentikasi petugas (JWT) dan hak akses per peran.
 * <p>API key tetap berlaku untuk integrasi mesin-ke-mesin, sedangkan manusia
 * memakai token yang menyebutkan siapa dirinya agar jejak audit bermakna.</p>
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AuthRbacTest {

    static final int PORT = 18082;
    static final String KEY = "kunci-auth";
    static final String BASE = "http://localhost:" + PORT + "/api";

    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String tokenAdmin;
    static String tokenPendaftaran;
    static String tokenManajemen;

    @BeforeAll
    static void mulai() {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:auth;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, KEY);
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

    static Hasil kirimDenganApiKey(String method, String path, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json")
                .header("X-Api-Key", KEY)
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                                             : HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(), r.body().isEmpty() ? null : json.readTree(r.body()));
    }

    static Hasil login(String username, String password) throws Exception {
        return kirim("POST", "/auth/login",
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password), null);
    }

    static String token(String username, String password) throws Exception {
        Hasil h = login(username, password);
        assertEquals(200, h.status(), "login " + username + " gagal: " + h.body());
        return h.body().at("/response/token").asText();
    }

    static String pasienJson(String nik, String bpjs, String nama) {
        return """
            {"nik":"%s","noBpjs":"%s","nama":"%s","jenisKelamin":"L","tanggalLahir":"1990-05-17",
             "alamat":"Jember","noHp":"081234567890"}""".formatted(nik, bpjs, nama);
    }

    @Test @Order(1)
    void loginMengembalikanTokenTanpaMembocorkanKataSandi() throws Exception {
        Hasil h = login("admin", "admin123");
        assertEquals(200, h.status());
        tokenAdmin = h.body().at("/response/token").asText();
        assertFalse(tokenAdmin.isBlank());
        assertEquals("ADMIN", h.body().at("/response/petugas/peran").asText());
        assertFalse(h.body().toString().contains("kataSandi"), "hash kata sandi tidak boleh ikut terkirim");
    }

    @Test @Order(2)
    void kataSandiSalahDitolak() throws Exception {
        assertEquals(401, login("admin", "salah").status());
    }

    @Test @Order(3)
    void usernameTidakAdaDitolak() throws Exception {
        assertEquals(401, login("tidak-ada", "apa-saja").status());
    }

    @Test @Order(4)
    void tanpaKredensialDitolak() throws Exception {
        assertEquals(401, kirim("GET", "/poli", null, null).status());
    }

    @Test @Order(5)
    void tokenBerlakuUntukEndpoint() throws Exception {
        assertEquals(200, kirim("GET", "/poli", null, tokenAdmin).status());
    }

    @Test @Order(6)
    void tokenYangDiubahDitolak() throws Exception {
        // Ubah satu karakter di payload; tanda tangan tidak lagi cocok.
        String[] bagian = tokenAdmin.split("\\.");
        String payload = new String(java.util.Base64.getUrlDecoder().decode(bagian[1]));
        String palsu = bagian[0] + "." + java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.replace("ADMIN", "ADMINX").getBytes()) + "." + bagian[2];
        assertEquals(401, kirim("GET", "/poli", null, palsu).status());
    }

    @Test @Order(7)
    void apiKeyMasihBerlakuUntukMesin() throws Exception {
        assertEquals(200, kirimDenganApiKey("GET", "/poli", null).status());
    }

    @Test @Order(8)
    void manajemenTidakBolehMendaftarkanPasien() throws Exception {
        tokenManajemen = token("manajemen", "manajemen123");
        assertEquals(403, kirim("POST", "/pasien",
                pasienJson("3509010101900011", null, "Coba Manajemen"), tokenManajemen).status());
    }

    @Test @Order(9)
    void pendaftaranBolehMendaftarkanPasien() throws Exception {
        tokenPendaftaran = token("pendaftaran", "pendaftaran123");
        Hasil h = kirim("POST", "/pasien",
                pasienJson("3509010101900012", "0001112223334", "Siti Lengkap"), tokenPendaftaran);
        assertEquals(201, h.status(), String.valueOf(h.body()));
    }

    @Test @Order(10)
    void manajemenMelihatNikTersamarPendaftaranMelihatLengkap() throws Exception {
        String rm = "RM-000001";
        String nikManajemen = kirim("GET", "/pasien/" + rm, null, tokenManajemen)
                .body().at("/response/nik").asText();
        String nikPendaftaran = kirim("GET", "/pasien/" + rm, null, tokenPendaftaran)
                .body().at("/response/nik").asText();

        assertTrue(nikManajemen.contains("*"), "NIK harus disamarkan untuk peran manajemen: " + nikManajemen);
        assertFalse(nikManajemen.matches("\\d{16}"));
        assertEquals("3509010101900012", nikPendaftaran, "pendaftaran perlu NIK lengkap untuk verifikasi");
    }

    @Test @Order(11)
    void auditMencatatSiapaYangMendaftarkanPasien() throws Exception {
        Hasil h = kirim("GET", "/audit?ukuran=50", null, tokenAdmin);
        assertEquals(200, h.status(), String.valueOf(h.body()));

        JsonNode pembuatan = null;
        for (JsonNode n : h.body().get("response")) {
            if (n.get("aksi").asText().equals("CREATE") && n.get("entitas").asText().equals("pasien")) pembuatan = n;
        }
        assertNotNull(pembuatan, "perubahan pasien harus tercatat di audit: " + h.body());
        assertEquals("pendaftaran", pembuatan.get("aktor").asText());
        assertEquals("RM-000001", pembuatan.get("kunci").asText());
    }

    @Test @Order(12)
    void hanyaAdminYangBolehMelihatAudit() throws Exception {
        assertEquals(403, kirim("GET", "/audit", null, tokenPendaftaran).status());
    }

    @Test @Order(13)
    void manajemenTidakBolehMengambilAntrean() throws Exception {
        String body = """
            {"noRm":"RM-000001","kodePoli":"UMU","tanggal":"%s","jenisPasien":"UMUM"}"""
                .formatted(java.time.LocalDate.now());
        assertEquals(403, kirim("POST", "/antrean", body, tokenManajemen).status());
    }

    @Test @Order(14)
    void pasienBersarangDiAntreanJugaDisamarkan() throws Exception {
        String hariIni = java.time.LocalDate.now().toString();
        String body = """
            {"noRm":"RM-000001","kodePoli":"UMU","tanggal":"%s","jenisPasien":"UMUM"}""".formatted(hariIni);
        Hasil dibuat = kirim("POST", "/antrean", body, tokenPendaftaran);
        assertEquals(201, dibuat.status(), String.valueOf(dibuat.body()));
        String kode = dibuat.body().at("/response/kodeBooking").asText();

        // Detail antrean oleh manajemen: NIK pasien di dalamnya tetap tersamar.
        String nikManajemen = kirim("GET", "/antrean/" + kode, null, tokenManajemen)
                .body().at("/response/pasien/nik").asText();
        assertTrue(nikManajemen.contains("*"), "NIK bersarang bocor ke manajemen: " + nikManajemen);

        // Daftar antrean juga tidak boleh membocorkan PII ke manajemen.
        String daftar = kirim("GET", "/antrean?tanggal=" + hariIni, null, tokenManajemen).body().toString();
        assertFalse(daftar.contains("3509010101900012"), "NIK lengkap bocor lewat daftar antrean");

        // Pendaftaran tetap melihat lengkap.
        String nikPendaftaran = kirim("GET", "/antrean/" + kode, null, tokenPendaftaran)
                .body().at("/response/pasien/nik").asText();
        assertEquals("3509010101900012", nikPendaftaran);
    }
}
