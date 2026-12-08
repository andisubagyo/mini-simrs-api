package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import id.portofolio.simrs.dto.AntreanRequest;
import id.portofolio.simrs.dto.PasienRequest;
import id.portofolio.simrs.entity.Pasien.JenisKelamin;
import id.portofolio.simrs.service.AntreanService;
import id.portofolio.simrs.service.Migrasi;
import id.portofolio.simrs.service.Database;
import id.portofolio.simrs.service.PasienService;
import java.time.LocalDate;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.*;

/**
 * Dashboard memanggil ringkasan setiap beberapa detik. Jumlah query untuk
 * menghitung ringkasan tidak boleh bertambah setiap ada poli baru (N+1).
 */
class RingkasanQueryTest {

    static Database db;
    static AntreanService antrean;
    static Statistics stats;

    @BeforeAll
    static void mulai() {
        db = new Database(Map.of(
                "jakarta.persistence.jdbc.url", "jdbc:h2:mem:ringkasan;DB_CLOSE_DELAY=-1",
                "hibernate.generate_statistics", "true"));
        Migrasi.isiPoliBilaKosong(db);
        antrean = new AntreanService(db);
        stats = db.tx(em -> em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics());

        PasienService pasien = new PasienService(db);
        String rm = pasien.tambah(new PasienRequest("3509011705900009", null, "Uji Ringkasan",
                JenisKelamin.L, LocalDate.of(1990, 5, 17), null, null)).getNoRm();
        antrean.ambilNomor(new AntreanRequest(rm, "UMU", LocalDate.now(), "UMUM", null));
    }

    @AfterAll
    static void selesai() {
        db.close();
    }

    @Test
    void jumlahQueryRingkasanTidakBertambahPerPoli() {
        // Pastikan data ada, lalu mulai hitung dari nol.
        assertFalse(antrean.semuaPoli().isEmpty());
        stats.clear();

        long sebelum = stats.getQueryExecutionCount();
        int jumlahPoli = antrean.ringkasan(LocalDate.now()).size();
        long sesudah = stats.getQueryExecutionCount();

        long query = sesudah - sebelum;
        // 5 poli di data awal: implementasi N+1 memakai 1 + jumlahPoli query.
        assertTrue(jumlahPoli >= 5, "butuh beberapa poli untuk menguji N+1");
        assertTrue(query <= 2, "ringkasan memakai " + query + " query untuk " + jumlahPoli + " poli");
    }
}
