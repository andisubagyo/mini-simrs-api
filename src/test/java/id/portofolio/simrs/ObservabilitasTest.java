package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.glassfish.grizzly.http.server.HttpServer;
import org.junit.jupiter.api.*;

/**
 * Observability minimal ala produksi: setiap respons membawa ID permintaan
 * agar satu kejadian bisa dilacak dari log server sampai keluhan pengguna.
 * ID dari klien (load balancer/proxy) diteruskan apa adanya.
 */
class ObservabilitasTest {

    static final int PORT = 18089;
    static final String BASE = "http://localhost:" + PORT + "/api";
    static final String KEY = "kunci-observabilitas";

    static HttpServer server;
    static id.portofolio.simrs.service.Database db;
    static final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    static void mulai() {
        db = new id.portofolio.simrs.service.Database(
                Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:observabilitas;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, KEY);
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    static HttpResponse<String> kirim(String path, String requestId, boolean pakaiKey) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path));
        if (requestId != null) b.header("X-Request-Id", requestId);
        if (pakaiKey) b.header("X-Api-Key", KEY);
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void responsSelaluMembawaRequestId() throws Exception {
        HttpResponse<String> r = kirim("/status", null, false);
        assertEquals(200, r.statusCode());
        String id = r.headers().firstValue("X-Request-Id").orElse("");
        assertFalse(id.isBlank(), "setiap respons harus punya X-Request-Id agar bisa dilacak di log");
    }

    @Test
    void requestIdDariKlienDiteruskan() throws Exception {
        HttpResponse<String> r = kirim("/status", "uji-lacak-123", false);
        assertEquals("uji-lacak-123", r.headers().firstValue("X-Request-Id").orElse(""),
                "ID dari proxy/klien harus dipakai ulang, bukan diganti");
    }

    @Test
    void requestIdBerbedaUntukSetiapPermintaanBaru() throws Exception {
        Set<String> terlihat = new HashSet<>();
        for (int i = 0; i < 10; i++) {
            terlihat.add(kirim("/status", null, false).headers().firstValue("X-Request-Id").orElse(""));
        }
        assertEquals(10, terlihat.size(), "tanpa ID dari klien, server harus membuat ID unik sendiri");
    }

    @Test
    void requestIdTetapAdaSaatPermintaanDitolak() throws Exception {
        HttpResponse<String> r = kirim("/poli", null, false); // tanpa kredensial
        assertEquals(401, r.statusCode());
        assertFalse(r.headers().firstValue("X-Request-Id").orElse("").isBlank(),
                "respons error juga harus bisa dilacak");
    }

    @Test
    void requestIdDariKlienYangTerlaluPanjangDitolakAtauDipangkas() throws Exception {
        HttpResponse<String> r = kirim("/status", "x".repeat(500), false);
        String id = r.headers().firstValue("X-Request-Id").orElse("");
        // Nilai tak wajar tidak boleh masuk mentah ke log (cegah log injection/banjir data).
        assertTrue(id.length() <= 64, "X-Request-Id maksimal 64 karakter, diterima: " + id.length());
    }
}
