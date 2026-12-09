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
 * Tagihan menutup rantai layanan: pasien datang, dilayani, diresepkan, lalu
 * dibayar. Tagihan menempel pada kunjungan agar total biaya satu episode
 * layanan dapat dihitung dan diaudit.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TagihanTest {

    static final int PORT = 18091;
    static final String BASE = "http://localhost:" + PORT + "/api";
    static final String HARI_INI = LocalDate.now().toString();

    static HttpServer server;
    static Database db;
    static final HttpClient http = HttpClient.newHttpClient();
    static final ObjectMapper json = new ObjectMapper();

    static String tokenDokter;
    static String tokenPendaftaran;
    static String tokenManajemen;
    static String kodeBooking;
    static long idItem;

    @BeforeAll
    static void mulai() throws Exception {
        db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:tagihan;DB_CLOSE_DELAY=-1"));
        server = Main.start(PORT, db, "kunci-tagihan");
        tokenPendaftaran = login("pendaftaran", "pendaftaran123");
        tokenDokter = login("dokter", "dokter123");
        tokenManajemen = login("manajemen", "manajemen123");

        String noRm = kirim("POST", "/pasien", """
                {"nik":"3509010303900001","nama":"Pasien Tagihan","jenisKelamin":"P",
                 "tanggalLahir":"1993-03-03"}""", tokenPendaftaran).body().at("/response/noRm").asText();

        kodeBooking = kirim("POST", "/antrean", """
                {"noRm":"%s","kodePoli":"UMU","tanggal":"%s","jenisPasien":"UMUM"}"""
                .formatted(noRm, HARI_INI), tokenPendaftaran).body().at("/response/kodeBooking").asText();
        kirim("PATCH", "/antrean/" + kodeBooking + "/status", "{\"status\":\"DIPANGGIL\"}", tokenDokter);
        kirim("PATCH", "/antrean/" + kodeBooking + "/status", "{\"status\":\"DILAYANI\"}", tokenDokter);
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

    static String login(String user, String password) throws Exception {
        Hasil h = kirim("POST", "/auth/login",
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(user, password), null);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        return h.body().at("/response/token").asText();
    }

    @Test @Order(1)
    void tagihanAwalKosongDenganTotalNol() throws Exception {
        Hasil h = kirim("GET", "/antrean/" + kodeBooking + "/kunjungan/tagihan", null, tokenPendaftaran);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals(0, h.body().at("/response/total").asInt());
        assertEquals(0, h.body().at("/response/item").size());
        assertEquals("BELUM_DIBAYAR", h.body().at("/response/status").asText());
    }

    @Test @Order(2)
    void pendaftaranMenambahItemBiaya() throws Exception {
        Hasil h = kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"keterangan\":\"Konsultasi dokter umum\",\"kategori\":\"KONSULTASI\",\"harga\":50000}",
                tokenPendaftaran);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        idItem = h.body().at("/response/item/0/id").asLong();
        assertTrue(idItem > 0);
        assertEquals(50000, h.body().at("/response/total").asInt());
    }

    @Test @Order(3)
    void beberapaItemDijumlahkan() throws Exception {
        Hasil h = kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"keterangan\":\"Paracetamol 500 mg\",\"kategori\":\"OBAT\",\"harga\":15000}",
                tokenPendaftaran);
        assertEquals(201, h.status(), String.valueOf(h.body()));
        assertEquals(65000, h.body().at("/response/total").asInt());
        assertEquals(2, h.body().at("/response/item").size());
    }

    @Test @Order(4)
    void tagihanBisaDilunasiSekali() throws Exception {
        Hasil h = kirim("PATCH", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"lunas\":true}", tokenPendaftaran);
        assertEquals(200, h.status(), String.valueOf(h.body()));
        assertEquals("LUNAS", h.body().at("/response/status").asText());
        assertNotNull(h.body().at("/response/dibayarPada").asText(null));
    }

    @Test @Order(5)
    void tagihanLunasTidakBisaDitambah() throws Exception {
        assertEquals(409, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"keterangan\":\"Tambahan\",\"kategori\":\"TINDAKAN\",\"harga\":10000}",
                tokenPendaftaran).status());
        assertEquals(409, kirim("PATCH", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"lunas\":true}", tokenPendaftaran).status(), "tidak boleh dibayar dua kali");
    }

    @Test @Order(6)
    void hanyaPetugasAdministrasiYangBolehMengubahTagihan() throws Exception {
        // Dokter menulis resep, bukan mengurus uang; manajemen melihat saja.
        assertEquals(403, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"keterangan\":\"X\",\"kategori\":\"OBAT\",\"harga\":1}", tokenDokter).status());
        assertEquals(403, kirim("PATCH", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"lunas\":true}", tokenManajemen).status());
        assertEquals(200, kirim("GET", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                null, tokenManajemen).status(), "manajemen boleh melihat total biaya");
    }

    @Test @Order(7)
    void dataTagihanTidakValidDitolak() throws Exception {
        assertEquals(400, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"kategori\":\"OBAT\",\"harga\":1000}", tokenPendaftaran).status(),
                "keterangan wajib");
        assertEquals(400, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"keterangan\":\"X\",\"kategori\":\"OBAT\",\"harga\":-5}", tokenPendaftaran).status(),
                "harga tidak boleh negatif");
        assertEquals(400, kirim("POST", "/antrean/" + kodeBooking + "/kunjungan/tagihan",
                "{\"keterangan\":\"X\",\"kategori\":\"SALAH\",\"harga\":1000}", tokenPendaftaran).status(),
                "kategori harus dikenal");
    }

    @Test @Order(8)
    void tagihanButuhKunjungan() throws Exception {
        assertEquals(404, kirim("GET", "/antrean/tidak-ada/kunjungan/tagihan", null, tokenPendaftaran).status());
    }

    private String layani(String kode) throws Exception {
        kirim("PATCH", "/antrean/" + kode + "/status", "{\"status\":\"DIPANGGIL\"}", tokenDokter);
        kirim("PATCH", "/antrean/" + kode + "/status", "{\"status\":\"DILAYANI\"}", tokenDokter);
        return kode;
    }

    @Test @Order(9)
    void tagihanMenampilkanPenjaminTurunanDariJenisPasien() throws Exception {
        assertEquals("TUNAI", kirim("GET", "/antrean/" + kodeBooking + "/kunjungan/tagihan", null,
                tokenPendaftaran).body().at("/response/penjamin").asText(), "antrean UMUM berpenjamin TUNAI");

        String noRm = kirim("POST", "/pasien", """
                {"nik":"3509010303900002","noBpjs":"0003030303030","nama":"Pasien JKN Tagihan",
                 "jenisKelamin":"L","tanggalLahir":"1980-01-01"}""", tokenPendaftaran)
                .body().at("/response/noRm").asText();
        String kode = kirim("POST", "/antrean", """
                {"noRm":"%s","kodePoli":"UMU","tanggal":"%s","jenisPasien":"JKN"}"""
                .formatted(noRm, HARI_INI), tokenPendaftaran).body().at("/response/kodeBooking").asText();
        layani(kode);
        assertEquals("BPJS", kirim("GET", "/antrean/" + kode + "/kunjungan/tagihan", null,
                tokenPendaftaran).body().at("/response/penjamin").asText());
    }

    @Test @Order(10)
    void tagihanMenampilkanAsuransiDanNomorPolisDariPendaftaranOnline() throws Exception {
        Hasil aj = kirim("POST", "/pendaftaran-online", """
                {"nama":"Pasien Asuransi","nik":"3509010303900003","jenisKelamin":"P","tanggalLahir":"1990-02-02",
                 "kodePoli":"UMU","tanggal":"%s","keluhan":"Kontrol","penjamin":"ASURANSI","nomorPolis":"POL-777"}"""
                .formatted(HARI_INI), null);
        assertEquals(201, aj.status(), String.valueOf(aj.body()));
        Hasil k = kirim("POST", "/pendaftaran-online/" + aj.body().at("/response/kode").asText() + "/konfirmasi",
                "{}", tokenPendaftaran);
        assertEquals(201, k.status(), String.valueOf(k.body()));
        String kode = layani(k.body().at("/response/kodeBooking").asText());
        Hasil t = kirim("GET", "/antrean/" + kode + "/kunjungan/tagihan", null, tokenPendaftaran);
        assertEquals("ASURANSI", t.body().at("/response/penjamin").asText(), String.valueOf(t.body()));
        assertEquals("POL-777", t.body().at("/response/nomorPolis").asText());
    }
}
