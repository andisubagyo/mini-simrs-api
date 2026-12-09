package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import id.portofolio.simrs.dev.GatewayVclaimTiruan;
import id.portofolio.simrs.service.ApiException;
import id.portofolio.simrs.service.VclaimClient;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.*;

/**
 * Gateway tiruan adalah alat pengembangan agar integrasi VClaim dapat
 * dijalankan dan diuji tanpa kredensial resmi: ia memeriksa tanda tangan
 * dan membalas payload terenkripsi persis seperti kontrak sandbox.
 */
class GatewayVclaimTiruanTest {

    static final int PORT = 18101;
    static final String CONS_ID = "99999";
    static final String SECRET = "rahasia-gateway";
    static final String USER_KEY = "kunci-gateway";

    static GatewayVclaimTiruan gateway;
    static VclaimClient klien;

    @BeforeAll
    static void mulai() throws Exception {
        gateway = GatewayVclaimTiruan.mulai(PORT, CONS_ID, SECRET, USER_KEY);
        klien = new VclaimClient("http://localhost:" + PORT, CONS_ID, SECRET, USER_KEY, Duration.ofSeconds(3));
    }

    @AfterAll
    static void selesai() {
        gateway.close();
    }

    @Test
    void menerimaTandaTanganYangSahDanMengembalikanPeserta() {
        VclaimClient.PesertaBpjs p = klien.peserta("0001234567890", LocalDate.of(2026, 12, 8));
        assertEquals("0001234567890", p.noKartu());
        assertEquals("Budi Peserta", p.nama());
        assertEquals("AKTIF", p.statusPeserta());
        assertTrue(gateway.terakhir().tandaTanganSah(), "gateway harus memverifikasi X-signature");
        assertEquals(CONS_ID, gateway.terakhir().consId());
        assertEquals(USER_KEY, gateway.terakhir().userKey());
    }

    @Test
    void menolakTandaTanganYangSalah() {
        VclaimClient salah = new VclaimClient("http://localhost:" + PORT, CONS_ID, "secret-keliru",
                USER_KEY, Duration.ofSeconds(3));
        assertEquals(502, assertThrows(ApiException.class,
                () -> salah.peserta("0001234567890", LocalDate.now())).getStatus());
        assertFalse(gateway.terakhir().tandaTanganSah());
    }

    @Test
    void pesertaTidakAdaDilaporkan404() {
        assertThrows(ApiException.class, () -> klien.peserta("0000000000000", LocalDate.now()));
    }
}
