package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import id.portofolio.simrs.service.Database;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.glassfish.grizzly.http.server.HttpServer;
import org.junit.jupiter.api.*;

/**
 * Uji khusus untuk celah kerapuhan: beberapa pendaftaran pasien dengan NIK atau
 * nomor BPJS yang sama dikirim BERSAMAAN. Hasil yang benar adalah satu 201 dan
 * sisanya 409 (konflik) — bukan 500 dari pelanggaran unique constraint.
 */
class PasienKonkurenTest {

    static final int PORT = 18081;
    static final String KEY = "kunci-konkuren";
    static final String BASE = "http://localhost:" + PORT + "/api";

    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    static void mulai() {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:konkuren;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, KEY);
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    static int daftar(String json) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + "/pasien"))
                .header("Content-Type", "application/json")
                .header("X-Api-Key", KEY)
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return http.send(req, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    static String pasienJson(String nik, String bpjs, String nama) {
        return """
            {"nik":"%s","noBpjs":"%s","nama":"%s","jenisKelamin":"L","tanggalLahir":"1990-05-17",
             "alamat":"Jember","noHp":"081234567890"}""".formatted(nik, bpjs, nama);
    }

    /** Kirim semua body serentak (dilepas bersamaan oleh latch), kembalikan status code. */
    static List<Integer> serentak(List<String> bodies) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(bodies.size());
        CountDownLatch siap = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        try {
            for (String body : bodies) {
                futures.add(pool.submit(() -> {
                    siap.await();
                    return daftar(body);
                }));
            }
            siap.countDown();
            List<Integer> hasil = new ArrayList<>();
            for (Future<Integer> f : futures) hasil.add(f.get(30, TimeUnit.SECONDS));
            return hasil;
        } finally {
            pool.shutdownNow();
        }
    }

    static void periksaSatuMenangSisanya409(List<Integer> status) {
        assertFalse(status.contains(500), "tidak boleh ada 500, status: " + status);
        assertEquals(1, status.stream().filter(s -> s == 201).count(),
                "hanya satu yang boleh dibuat, status: " + status);
        assertEquals(status.size() - 1, status.stream().filter(s -> s == 409).count(),
                "sisanya harus 409, status: " + status);
    }

    @Test
    void nikSamaDikirimBersamaan() throws Exception {
        String body = pasienJson("3509010101010001", "0000000000001", "Uji NIK Bersamaan");
        List<String> bodies = new ArrayList<>();
        for (int i = 0; i < 12; i++) bodies.add(body);
        periksaSatuMenangSisanya409(serentak(bodies));
    }

    @Test
    void bpjsSamaDikirimBersamaan() throws Exception {
        // NIK berbeda (masing-masing unik), tetapi nomor BPJS-nya sama.
        List<String> bodies = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            bodies.add(pasienJson(String.format("350901020202%04d", i), "0000000000002", "Uji BPJS " + i));
        }
        periksaSatuMenangSisanya409(serentak(bodies));
    }
}
