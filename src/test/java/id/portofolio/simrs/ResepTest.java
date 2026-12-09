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
 * Resep obat adalah bagian pertama rekam medis yang menempel di kunjungan.
 * Tanpa resep, kunjungan hanya berisi diagnosis; farmasi dan tagihan belum
 * punya data untuk dikerjakan. Resep hanya sah selama kunjungan BERLANGSUNG
 * dan hanya ditulis oleh tenaga klinis.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ResepTest {

    static final int PORT = 18088;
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
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:resep;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, "kunci-resep");
        tokenPendaftaran = login("pendaftaran");
        tokenDokter = login("dokter");

        noRm = kirim("POST", "/pasien", """
                {"nik":"3509010202900001","nama":"Pasien Resep","jenisKelamin":"L",
                 "tanggalLahir":"1990-02-02"}""", tokenPendaftaran)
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

    static String status(String tujuan) throws Exception {
        return kirim("PATCH", "/antrean/" + kodeBooking + "/status",
                "{\"status\":\"" + tujuan + "\"}", tokenDokter).body().at("/response/status").asText();
    }

    static String resep(String obat, String dosis, int jumlah, String aturan) throws Exception {
        return """
                {"obat":"%s","dosis":"%s","jumlah":%d,"aturanPakai":"%s"}"""
                .formatted(obat, dosis, jumlah, aturan);
    }

    @Test @Order(1)
    void resepButuhKunjunganYangSudahDibuka() throws Exception {
        Hasil h = kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/resep",
                resep("Paracetamol 500 mg", "3x1", 10, "sesudah makan"), tokenDokter);
        assertEquals(404, h.status(), "belum DILAYANI berarti belum ada kunjungan: " + h.body());
    }

    @Test @Order(2)
    void dokterBisaMenulisResepSaatKunjunganBerlangsung() throws Exception {
        assertEquals("DIPANGGIL", status("DIPANGGIL"));
        assertEquals("DILAYANI", status("DILAYANI"));

        Hasil h = kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/resep",
                resep("Paracetamol 500 mg", "3x1", 10, "sesudah makan"), tokenDokter);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        assertEquals("Paracetamol 500 mg", h.body().at("/response/obat").asText());
        assertEquals("3x1", h.body().at("/response/dosis").asText());
        assertEquals(10, h.body().at("/response/jumlah").asInt());
        assertEquals("sesudah makan", h.body().at("/response/aturanPakai").asText());
        assertTrue(h.body().at("/response/dibuatPada").asText().length() > 0);

        Hasil kedua = kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/resep",
                resep("Amoxicillin 500 mg", "3x1", 15, "habiskan"), tokenDokter);
        assertEquals(201, kedua.status(), String.valueOf(kedua.body()));
    }

    @Test @Order(3)
    void daftarResepBisaDibacaTenagaKlinis() throws Exception {
        Hasil h = kirim("GET", "/antrean/" + kodeBooking + "/kunjungan/resep", null, tokenDokter);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals(2, h.body().get("response").size());
        assertEquals("Paracetamol 500 mg", h.body().at("/response/0/obat").asText());
        assertEquals("Amoxicillin 500 mg", h.body().at("/response/1/obat").asText());
    }

    @Test @Order(4)
    void kunjunganMenampilkanResepnya() throws Exception {
        Hasil h = kirim("GET", "/antrean/" + kodeBooking + "/kunjungan", null, tokenDokter);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals(2, h.body().at("/response/resep").size(),
                "resep harus ikut pada catatan kunjungan: " + h.body());
    }

    @Test @Order(5)
    void pendaftaranTidakBolehMenulisMaupunMembacaResep() throws Exception {
        assertEquals(403, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/resep",
                resep("Obat Bebas", "1x1", 1, null), tokenPendaftaran).status());
        assertEquals(403, kirim("GET", "/antrean/" + kodeBooking + "/kunjungan/resep",
                null, tokenPendaftaran).status());
    }

    @Test @Order(6)
    void resepTidakValidDitolak() throws Exception {
        assertEquals(400, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/resep",
                "{\"dosis\":\"3x1\",\"jumlah\":5}", tokenDokter).status(),
                "nama obat wajib diisi");
        assertEquals(400, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/resep",
                resep("Paracetamol", "3x1", 0, null), tokenDokter).status(),
                "jumlah minimal 1");
        assertEquals(400, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/resep",
                "{\"obat\":\"Paracetamol\",\"dosis\":\"3x1\",\"jumlah\":\"banyak\"}", tokenDokter).status(),
                "jumlah harus angka");
    }

    @Test @Order(7)
    void resepTidakBisaDitambahSetelahKunjunganSelesai() throws Exception {
        Hasil tutup = kirim("PATCH", "/antrean/" + kodeBooking + "/kunjungan",
                "{\"keluhan\":\"Demam\",\"diagnosis\":\"A91\"}", tokenDokter);
        assertEquals(200, tutup.status(), String.valueOf(tutup.body()));

        // Rekam medis bukan draf: setelah selesai, resep tidak boleh berubah.
        assertEquals(409, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/resep",
                resep("Paracetamol 500 mg", "3x1", 10, null), tokenDokter).status());

        Hasil daftar = kirim("GET", "/antrean/" + kodeBooking + "/kunjungan/resep", null, tokenDokter);
        assertEquals(2, daftar.body().get("response").size(), "resep lama tetap bisa dibaca");
    }

    @Test @Order(8)
    void riwayatKunjunganMemuatResep() throws Exception {
        Hasil h = kirim("GET", "/pasien/" + noRm + "/kunjungan", null, tokenDokter);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals(2, h.body().at("/response/0/resep").size(),
                "riwayat harus membawa resep tiap kunjungan: " + h.body());
    }
}
