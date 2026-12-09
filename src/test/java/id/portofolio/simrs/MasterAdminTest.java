package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import id.portofolio.simrs.service.Database;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;
import org.glassfish.grizzly.http.server.HttpServer;
import org.junit.jupiter.api.*;

/** Master dokter/poli/jadwal: baca per dokter, tulis khusus ADMIN, hapus tidak boleh merusak data terpakai. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MasterAdminTest {

    static final int PORT = 18091;
    static final String BASE = "http://localhost:" + PORT + "/api";
    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String admin, pendaftaran, dokter;
    static final LocalDate BESOK = LocalDate.now().plusDays(1);
    static String jadwalBaruId;
    static String jadwalSeninIntId;
    static final LocalDate SENIN = LocalDate.now().with(DayOfWeek.MONDAY).isBefore(LocalDate.now())
            ? LocalDate.now().with(DayOfWeek.MONDAY).plusWeeks(1)
            : LocalDate.now().with(DayOfWeek.MONDAY);

    @BeforeAll
    static void mulai() throws Exception {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:masteradmin;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, "kunci-master");
        admin = login("admin");
        pendaftaran = login("pendaftaran");
        dokter = login("dokter");
    }

    @AfterAll
    static void selesai() {
        server.shutdownNow();
        db.close();
    }

    record Hasil(int status, JsonNode body) { }

    static Hasil kirim(String method, String path, String body, String bearer) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(BASE + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                                             : HttpRequest.BodyPublishers.ofString(body));
        if (bearer != null) b.header("Authorization", "Bearer " + bearer);
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Hasil(r.statusCode(), r.body().isEmpty() ? null : json.readTree(r.body()));
    }

    static String login(String user) throws Exception {
        Hasil h = kirim("POST", "/auth/login",
                "{\"username\":\"%s\",\"password\":\"%s123\"}".formatted(user, user), null);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        return h.body().at("/response/token").asText();
    }

    static String pasien(String nik, String nama) throws Exception {
        Hasil h = kirim("POST", "/pasien", """
                {"nik":"%s","nama":"%s","jenisKelamin":"L","tanggalLahir":"1990-05-17"}
                """.formatted(nik, nama), pendaftaran);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        return h.body().at("/response/noRm").asText();
    }

    static String dokterJson(String kode, String nama) {
        return """
                {"kodeDokter":"%s","nama":"%s","spesialisasi":"Uji","noSip":"SIP-%s"}""".formatted(kode, nama, kode);
    }

    static String jadwalJson(String kodeDokter, String poli, DayOfWeek hari, int kuota) {
        return """
                {"kodeDokter":"%s","poliKode":"%s","hari":"%s","jamMulai":"09:00","jamSelesai":"11:00","kuota":%d}"""
                .formatted(kodeDokter, poli, hari, kuota);
    }

    @Test @Order(1)
    void jadwalPerDokter() throws Exception {
        Hasil h = kirim("GET", "/dokter/D001/jadwal", null, pendaftaran);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        JsonNode sesi = h.body().get("response");
        assertTrue(sesi.size() >= 1 && sesi.size() <= 7, "sesi per dokter: " + sesi);
        for (JsonNode s : sesi) {
            assertFalse(s.path("hari").asText("").isBlank());
            assertFalse(s.path("jam").asText("").isBlank());
            assertTrue(s.path("kuota").asInt() > 0);
            assertFalse(s.at("/poli/kode").asText("").isBlank());
            if (s.get("hari").asText().equals("SENIN")) jadwalSeninIntId = s.get("id").asText();
        }
        assertNotNull(jadwalSeninIntId, "D001 praktik Senin");
        assertEquals(404, kirim("GET", "/dokter/TIDAKADA/jadwal", null, pendaftaran).status());
    }

    @Test @Order(2)
    void hanyaAdminBolehMenulisDokter() throws Exception {
        assertEquals(403, kirim("POST", "/dokter", dokterJson("D900", "dr. Uji Satu"), dokter).status());
        assertEquals(403, kirim("POST", "/dokter", dokterJson("D900", "dr. Uji Satu"), pendaftaran).status());
        Hasil h = kirim("POST", "/dokter", dokterJson("D900", "dr. Uji Satu"), admin);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        assertEquals("D900", h.body().at("/response/kodeDokter").asText());
        assertEquals(409, kirim("POST", "/dokter", dokterJson("D900", "dr. Kembar"), admin).status(),
                "kode dokter ganda harus 409");
        assertEquals(400, kirim("POST", "/dokter", dokterJson("D901", ""), admin).status(),
                "nama kosong harus 400");
    }

    @Test @Order(3)
    void adminMenambahPoliDanJadwalBaru() throws Exception {
        Hasil p = kirim("POST", "/poli", "{\"kode\":\"ZZY\",\"nama\":\"Poli Uji\",\"kuotaHarian\":10}", admin);
        assertEquals(201, p.status(), String.valueOf(p.body()));
        assertEquals(403, kirim("POST", "/poli",
                "{\"kode\":\"ZZX\",\"nama\":\"Poli Uji\",\"kuotaHarian\":10}", pendaftaran).status());

        Hasil j = kirim("POST", "/jadwal", jadwalJson("D900", "ZZY", BESOK.getDayOfWeek(), 3), admin);
        assertEquals(201, j.status(), String.valueOf(j.body()));
        jadwalBaruId = j.body().at("/response/id").asText();

        Hasil daftar = kirim("GET", "/jadwal?tanggal=" + BESOK, null, pendaftaran);
        boolean ada = false;
        for (JsonNode n : daftar.body().get("response")) {
            if (n.at("/dokter/kodeDokter").asText().equals("D900")) ada = true;
        }
        assertTrue(ada, "jadwal baru harus muncul pada hari berlakunya");

        assertEquals(409, kirim("POST", "/jadwal", jadwalJson("D900", "ZZY", BESOK.getDayOfWeek(), 3), admin).status(),
                "sesi kembar harus 409, bukan 500");
        assertEquals(400, kirim("POST", "/jadwal", jadwalJson("D900", "ZZY", DayOfWeek.SUNDAY, 0), admin).status(),
                "kuota 0 harus 400");
        assertEquals(400, kirim("POST", "/jadwal", jadwalJson("TIDAKADA", "ZZY", DayOfWeek.SUNDAY, 5), admin).status());
    }

    @Test @Order(4)
    void hapusJadwalYangDipakaiAntreanDitolak() throws Exception {
        String rm = pasien("3509010101905001", "Pasien Master Satu");
        Hasil a = kirim("POST", "/antrean", """
                {"noRm":"%s","kodePoli":"ZZY","tanggal":"%s","jenisPasien":"UMUM","jadwalId":%s}"""
                .formatted(rm, BESOK, jadwalBaruId), pendaftaran);
        assertEquals(201, a.status(), String.valueOf(a.body()));

        Hasil h = kirim("DELETE", "/jadwal/" + jadwalBaruId, null, admin);
        assertEquals(409, h.status(), String.valueOf(h.body()));
        assertTrue(h.body().at("/metadata/message").asText().toLowerCase().contains("antrean"),
                "pesan harus menyebut antrean: " + h.body());
        assertEquals(403, kirim("DELETE", "/jadwal/" + jadwalBaruId, null, pendaftaran).status());
    }

    @Test @Order(5)
    void nonaktifkanDokterMenyembunyikanTanpaMenghapusRiwayat() throws Exception {
        assertEquals(200, kirim("DELETE", "/dokter/D900", null, admin).status());

        Hasil daftar = kirim("GET", "/dokter", null, pendaftaran);
        for (JsonNode n : daftar.body().get("response")) {
            assertNotEquals("D900", n.get("kodeDokter").asText(), "dokter nonaktif tidak boleh tampil");
        }
        Hasil riwayat = kirim("GET", "/antrean?tanggal=" + BESOK + "&poli=ZZY", null, pendaftaran);
        assertEquals(200, riwayat.status());
        assertEquals("dr. Uji Satu", riwayat.body().at("/response/0/dokter/nama").asText(),
                "nama dokter tetap terlihat di antrean lama: " + riwayat.body());
    }

    @Test @Order(6)
    void ubahDokterDanJadwal() throws Exception {
        assertEquals(201, kirim("POST", "/dokter", dokterJson("D902", "dr. Ubah"), admin).status());
        Hasil u = kirim("PUT", "/dokter/D902", """
                {"kodeDokter":"D902","nama":"dr. Sudah Ubah","spesialisasi":"Baru","noSip":"SIP-902"}""", admin);
        assertEquals(200, u.status(), String.valueOf(u.body()));
        assertEquals("dr. Sudah Ubah", u.body().at("/response/nama").asText());
        assertEquals(404, kirim("PUT", "/dokter/TIDAKADA", dokterJson("TIDAKADA", "x"), admin).status());

        Hasil j = kirim("POST", "/jadwal", jadwalJson("D902", "ZZY", DayOfWeek.SATURDAY, 4), admin);
        assertEquals(201, j.status(), String.valueOf(j.body()));
        String id = j.body().at("/response/id").asText();
        Hasil ju = kirim("PUT", "/jadwal/" + id, jadwalJson("D902", "ZZY", DayOfWeek.SATURDAY, 8), admin);
        assertEquals(200, ju.status(), String.valueOf(ju.body()));
        assertEquals(8, ju.body().at("/response/kuota").asInt());
        assertEquals(200, kirim("DELETE", "/jadwal/" + id, null, admin).status(),
                "jadwal yang belum dipakai boleh dihapus");
    }

    @Test @Order(7)
    void poliBebasDihapusTetapiPoliTerpakaiDitolak() throws Exception {
        assertEquals(201, kirim("POST", "/poli",
                "{\"kode\":\"ZZZ\",\"nama\":\"Poli Sementara\",\"kuotaHarian\":5}", admin).status());
        Hasil u = kirim("PUT", "/poli/ZZZ", "{\"nama\":\"Poli Diubah\",\"kuotaHarian\":7}", admin);
        assertEquals(200, u.status(), String.valueOf(u.body()));
        assertEquals(7, u.body().at("/response/kuotaHarian").asInt());
        assertEquals(200, kirim("DELETE", "/poli/ZZZ", null, admin).status());
        assertEquals(404, kirim("DELETE", "/poli/ZZZ", null, admin).status());

        // INT dipakai jadwal; UMU dipakai antrean (tanpa jadwal) -> keduanya 409.
        Hasil dipakaiJadwal = kirim("DELETE", "/poli/INT", null, admin);
        assertEquals(409, dipakaiJadwal.status(), String.valueOf(dipakaiJadwal.body()));

        String rm = pasien("3509010101905002", "Pasien Master Dua");
        assertEquals(201, kirim("POST", "/antrean", """
                {"noRm":"%s","kodePoli":"UMU","tanggal":"%s","jenisPasien":"UMUM"}"""
                .formatted(rm, BESOK), pendaftaran).status());
        Hasil dipakaiAntrean = kirim("DELETE", "/poli/UMU", null, admin);
        assertEquals(409, dipakaiAntrean.status(), String.valueOf(dipakaiAntrean.body()));
        assertTrue(dipakaiAntrean.body().at("/metadata/message").asText().toLowerCase().contains("antrean"));
        assertEquals(403, kirim("DELETE", "/poli/UMU", null, pendaftaran).status());
    }
}
