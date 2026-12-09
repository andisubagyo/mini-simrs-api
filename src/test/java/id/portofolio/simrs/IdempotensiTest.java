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
import java.util.UUID;
import org.glassfish.grizzly.http.server.HttpServer;
import org.junit.jupiter.api.*;

/**
 * Idempotency key untuk POST pasien & antrean.
 * <p>Petugas sering menekan tombol dua kali atau klien melakukan retry setelah
 * timeout. Tanpa idempotency, retry menjadi 409 yang membingungkan. Dengan
 * header yang sama, server mengembalikan hasil yang SAMA persis.</p>
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IdempotensiTest {

    static final int PORT = 18084;
    static final String KEY = "kunci-idempotensi";
    static final String BASE = "http://localhost:" + PORT + "/api";

    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String token;
    static String rmPertama;

    @BeforeAll
    static void mulai() throws Exception {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:idempoten;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, KEY);

        HttpResponse<String> login = http.send(HttpRequest.newBuilder(URI.create(BASE + "/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"pendaftaran\",\"password\":\"pendaftaran123\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        token = json.readTree(login.body()).at("/response/token").asText();
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    record Hasil(int status, JsonNode body) { }

    static Hasil kirim(String method, String path, String body, String idempotencyKey) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                                             : HttpRequest.BodyPublishers.ofString(body));
        if (idempotencyKey != null) b.header("Idempotency-Key", idempotencyKey);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(), r.body().isEmpty() ? null : json.readTree(r.body()));
    }

    static String pasienJson(String nik, String nama) {
        return """
            {"nik":"%s","nama":"%s","jenisKelamin":"L","tanggalLahir":"1990-05-17",
             "alamat":"Jember","noHp":"081234567890"}""".formatted(nik, nama);
    }

    @Test @Order(1)
    void kirimBersamaDenganKeySamaHanyaMembuatSatuPasien() throws Exception {
        String kunci = UUID.randomUUID().toString();
        String body = pasienJson("3509011505900011", "Retry Pasien");

        Hasil pertama = kirim("POST", "/pasien", body, kunci);
        Hasil kedua = kirim("POST", "/pasien", body, kunci);

        assertEquals(201, pertama.status(), String.valueOf(pertama.body()));
        assertEquals(201, kedua.status(), "retry harus sukses, bukan 409: " + kedua.body());
        assertEquals(pertama.body().at("/response/noRm").asText(),
                kedua.body().at("/response/noRm").asText());
        rmPertama = pertama.body().at("/response/noRm").asText();

        Hasil cari = kirim("GET", "/pasien?q=Retry", null, null);
        assertEquals(1, cari.body().get("response").size());
    }

    @Test @Order(2)
    void keySamaDenganBodyBerbedaDitolak() throws Exception {
        String kunci = UUID.randomUUID().toString();
        assertEquals(201, kirim("POST", "/pasien", pasienJson("3509011505900022", "Satu"), kunci).status());
        assertEquals(422, kirim("POST", "/pasien", pasienJson("3509011505900033", "Dua"), kunci).status(),
                "key yang dipakai ulang untuk body lain harus ditolak");
    }

    @Test @Order(3)
    void tanpaKeyTetapBerperilakuNormal() throws Exception {
        assertEquals(201, kirim("POST", "/pasien", pasienJson("3509011505900044", "Tanpa Key"), null).status());
        assertEquals(409, kirim("POST", "/pasien", pasienJson("3509011505900044", "Tanpa Key"), null).status(),
                "tanpa key, duplikat tetap ditolak seperti sebelumnya");
    }

    @Test @Order(4)
    void retryAmbilAntreanMengembalikanKodeBookingYangSama() throws Exception {
        String hariIni = LocalDate.now().toString();
        String body = """
            {"noRm":"%s","kodePoli":"UMU","tanggal":"%s","jenisPasien":"UMUM"}""".formatted(rmPertama, hariIni);
        String kunci = UUID.randomUUID().toString();

        Hasil a = kirim("POST", "/antrean", body, kunci);
        Hasil b = kirim("POST", "/antrean", body, kunci);

        assertEquals(201, a.status(), String.valueOf(a.body()));
        assertEquals(201, b.status(), String.valueOf(b.body()));
        assertEquals(a.body().at("/response/kodeBooking").asText(),
                b.body().at("/response/kodeBooking").asText());
    }
}
