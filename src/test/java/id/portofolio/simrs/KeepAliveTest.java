package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import id.portofolio.simrs.service.Database;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.glassfish.grizzly.http.server.HttpServer;
import org.junit.jupiter.api.*;

/**
 * Menjaga koneksi tetap hidup. Grizzly memutus koneksi setelah request yang
 * membawa header {@code Upgrade: h2c}; klien HTTP (termasuk java.net.http)
 * bisa mengirim header itu, sehingga request berikutnya di koneksi yang sama
 * gagal ("header parser received no bytes"). Bila ini muncul lagi, uji ini
 * gagal sebelum menjadi kegagalan acak di uji lain.
 */
class KeepAliveTest {

    static final int PORT = 18094;
    static final String KEY = "kunci-keepalive";

    static HttpServer server;
    static Database db;

    @BeforeAll
    static void mulai() {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:keepalive;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, KEY);
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    /** Kirim satu request mentah lewat socket; kembalikan baris status. */
    static String minta(Socket soket, String permintaan) throws IOException {
        OutputStream keluar = soket.getOutputStream();
        keluar.write(permintaan.getBytes(StandardCharsets.UTF_8));
        keluar.flush();

        BufferedReader masuk = new BufferedReader(
                new InputStreamReader(soket.getInputStream(), StandardCharsets.ISO_8859_1));
        String status = masuk.readLine();
        int panjang = 0;
        for (String baris; (baris = masuk.readLine()) != null && !baris.isEmpty(); ) {
            if (baris.toLowerCase().startsWith("content-length:")) {
                panjang = Integer.parseInt(baris.substring(15).trim());
            }
        }
        for (int i = 0; i < panjang; i++) masuk.read();
        return status;
    }

    static String permintaanStatus(String tambahan) {
        return "GET /api/status HTTP/1.1\r\nHost: localhost\r\n" + tambahan + "\r\n";
    }

    @Test
    void koneksiTetapHidupSaatKlienMenawarkanUpgradeH2c() throws Exception {
        String tawaranH2c = "Upgrade: h2c\r\nConnection: Upgrade, HTTP2-Settings\r\n"
                + "HTTP2-Settings: AAMAAABkAAQAAP__\r\n";
        try (Socket soket = new Socket("localhost", PORT)) {
            assertEquals("HTTP/1.1 200 OK", minta(soket, permintaanStatus(tawaranH2c)),
                    "request pertama harus berhasil");
            assertEquals("HTTP/1.1 200 OK", minta(soket, permintaanStatus("Connection: keep-alive\r\n")),
                    "koneksi keep-alive tidak boleh diputus setelah tawaran Upgrade: h2c");
            assertEquals("HTTP/1.1 200 OK", minta(soket, permintaanStatus(tawaranH2c)),
                    "request berikutnya juga harus berhasil");
        }
    }
}
