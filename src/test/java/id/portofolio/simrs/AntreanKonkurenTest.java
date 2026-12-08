package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import id.portofolio.simrs.service.Database;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.LocalDate;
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
 * Uji celah pada ubah status antrean. Dua petugas menekan tombol yang berbeda
 * pada waktu yang hampir sama. Tepat satu perubahan boleh menang; permintaan
 * lain harus ditolak (409) atau dianggap tidak mengubah apa pun (200 dengan
 * status sudah sama), TIDAK BOLEH dua-duanya sukses mengubah status.
 */
class AntreanKonkurenTest {

    static final int PORT = 18083;
    static final String KEY = "kunci-antrean-konkuren";
    static final String BASE = "http://localhost:" + PORT + "/api";
    static final String HARI_INI = LocalDate.now().toString();

    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final SecureRandom acak = new SecureRandom();

    @BeforeAll
    static void mulai() {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:antrean-konkuren;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, KEY);
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    record Hasil(int status, String body) { }

    static Hasil kirim(String method, String path, String body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json")
                .header("X-Api-Key", KEY)
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                                             : HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(), r.body());
    }

    /** Buat pasien baru lalu ambil satu antrean; kembalikan kode booking. */
    static String siapkanAntrean() throws Exception {
        String nik = "3509" + String.format("%012d", acak.nextInt(1_000_000_000));
        String bpjs = String.format("%013d", acak.nextInt(1_000_000_000));
        String pasien = """
            {"nik":"%s","noBpjs":"%s","nama":"Uji Konkuren","jenisKelamin":"L",
             "tanggalLahir":"1990-05-17","alamat":"Jember","noHp":"081234567890"}"""
                .formatted(nik, bpjs);
        Hasil p = kirim("POST", "/pasien", pasien);
        assertEquals(201, p.status(), "gagal membuat pasien: " + p.body());
        String noRm = teks(p.body(), "noRm");
        String antrean = """
            {"noRm":"%s","kodePoli":"UMU","tanggal":"%s","jenisPasien":"JKN"}""".formatted(noRm, HARI_INI);
        Hasil a = kirim("POST", "/antrean", antrean);
        assertEquals(201, a.status(), "gagal membuat antrean: " + a.body());
        return teks(a.body(), "kodeBooking");
    }

    static String teks(String json, String field) {
        int i = json.indexOf("\"" + field + "\":\"");
        int mulai = i + field.length() + 4;
        return json.substring(mulai, json.indexOf('"', mulai));
    }

    /** Kirim semua perubahan status serentak (dilepas bersamaan oleh latch). */
    static List<Hasil> serentak(String kodeBooking, List<String> statusTujuan) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(statusTujuan.size());
        CountDownLatch siap = new CountDownLatch(1);
        List<Future<Hasil>> futures = new ArrayList<>();
        try {
            for (String tujuan : statusTujuan) {
                futures.add(pool.submit(() -> {
                    siap.await();
                    return kirim("PATCH", "/antrean/" + kodeBooking + "/status",
                            "{\"status\":\"" + tujuan + "\"}");
                }));
            }
            siap.countDown();
            List<Hasil> hasil = new ArrayList<>();
            for (Future<Hasil> f : futures) hasil.add(f.get(30, TimeUnit.SECONDS));
            return hasil;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void pembatalanYangSuksesTidakBolehTertimpaPerubahanLain() throws Exception {
        // Diulang beberapa kali supaya kedua request benar-benar bertabrakan.
        for (int putaran = 0; putaran < 8; putaran++) {
            String kodeBooking = siapkanAntrean();

            // Dari MENUNGGU: "Panggil" (DIPANGGIL) dan "Batal" (BATAL) sama-sama sah.
            List<Hasil> hasil = serentak(kodeBooking, List.of("DIPANGGIL", "BATAL"));

            assertFalse(hasil.stream().anyMatch(h -> h.status() == 500),
                    "ubah status tidak boleh gagal 500: " + hasil);
            for (Hasil h : hasil) {
                assertTrue(h.status() == 200 || h.status() == 409,
                        "hanya 200 atau 409 yang boleh: " + h);
            }

            // Invarian: BATAL adalah status akhir. Jika ada request BATAL yang
            // dijawab 200, perubahan itu tidak boleh hilang (tertimpa) — status
            // akhir wajib BATAL. Tanpa kunci baris, dua transaksi membaca
            // MENUNGGU bersama lalu saling menimpa, dan pembatalan bisa hilang.
            boolean batalSukses = hasil.stream()
                    .anyMatch(h -> h.status() == 200 && h.body().contains("\"status\":\"BATAL\""));
            if (batalSukses) {
                Hasil akhir = kirim("GET", "/antrean/" + kodeBooking, null);
                assertEquals(200, akhir.status());
                assertTrue(akhir.body().contains("\"status\":\"BATAL\""),
                        "pembatalan yang sukses hilang (lost update), putaran " + putaran
                                + ": " + akhir.body());
            }
        }
    }
}
