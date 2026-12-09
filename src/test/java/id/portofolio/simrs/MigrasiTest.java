package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import id.portofolio.simrs.service.Database;
import id.portofolio.simrs.service.Migrasi;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Skema sekarang dikelola Flyway, bukan hbm2ddl.auto. Yang harus terbukti:
 * migrasi jalan dari nol, aman dijalankan ulang, dan skema yang dihasilkan
 * memang cocok dengan entity (Hibernate validate akan menolak bila tidak).
 */
class MigrasiTest {

    static final String URL = "jdbc:h2:mem:migrasi;DB_CLOSE_DELAY=-1";

    @Test
    void migrasiDariDatabaseKosongBerhasil() throws Exception {
        // Database() menjalankan migrate lalu EntityManagerFactory dengan
        // hbm2ddl=none; bila tabel tidak lengkap, pembuatan EMF akan gagal.
        try (Database db = new Database(Map.of("jakarta.persistence.jdbc.url", URL))) {
            assertNotNull(db.tx(em -> em.createQuery("select count(p) from Poli p", Long.class).getSingleResult()));
        }
        try (Connection c = DriverManager.getConnection(URL, "sa", "");
             ResultSet r = c.getMetaData().getTables(null, null, "%", new String[]{"TABLE"})) {
            java.util.Set<String> tabel = new java.util.HashSet<>();
            while (r.next()) tabel.add(r.getString("TABLE_NAME").toLowerCase());
            assertTrue(tabel.containsAll(java.util.List.of(
                    "pasien", "poli", "antrean", "audit_log", "idempotency_record",
                    "flyway_schema_history")), "tabel tidak lengkap: " + tabel);
        }
    }

    @Test
    void migrasiKeduaTidakMenerapkanApaPun() {
        try (Database db = new Database(Map.of("jakarta.persistence.jdbc.url", URL))) {
            db.tx(em -> null);
        }
        Migrasi.Hasil kedua = Migrasi.jalankan(URL, "sa", "", false);
        assertEquals(0, kedua.jumlahDiterapkan(), "migrasi ulang tidak boleh menjalankan V1 lagi");
        assertTrue(kedua.sudahTerbaru());
    }

    @Test
    void skemaPendaftaranOnlineDanPenjaminAda() throws Exception {
        try (Database db = new Database(Map.of("jakarta.persistence.jdbc.url", URL))) { db.tx(em -> null); }
        try (Connection c = DriverManager.getConnection(URL, "sa", "");
             ResultSet r = c.getMetaData().getColumns(null, null, "PENDAFTARAN_ONLINE", "%")) {
            java.util.Set<String> kolom = new java.util.HashSet<>();
            while (r.next()) kolom.add(r.getString("COLUMN_NAME").toLowerCase());
            assertTrue(kolom.containsAll(java.util.List.of(
                    "kode", "nik", "no_bpjs", "penjamin", "status", "slot_pending", "antrean_id")),
                    "kolom pendaftaran_online tidak lengkap: " + kolom);
        }
        try (Connection c = DriverManager.getConnection(URL, "sa", "");
             ResultSet r = c.getMetaData().getColumns(null, null, "KUNJUNGAN", "%")) {
            java.util.Set<String> kolom = new java.util.HashSet<>();
            while (r.next()) kolom.add(r.getString("COLUMN_NAME").toLowerCase());
            assertTrue(kolom.containsAll(java.util.List.of("penjamin", "nomor_polis")),
                    "kolom kunjungan tidak lengkap: " + kolom);
        }
    }

    @Test
    void indeksUnikSlotAktifMenolakDuaAntreanSamaAktif() throws Exception {
        // Membuktikan constraint ada di skema nyata, bukan hanya di anotasi.
        try (Database db = new Database(Map.of("jakarta.persistence.jdbc.url", URL))) {
            db.tx(em -> null);
        }
        try (Connection c = DriverManager.getConnection(URL, "sa", "")) {
            c.createStatement().execute("insert into poli (kode, nama, kuota_harian) values ('ZZZ', 'Uji', 1)");
            c.createStatement().execute("""
                    insert into pasien (nik, nama, jenis_kelamin, tanggal_lahir, dibuat_pada)
                    values ('3509010101019999', 'Uji', 'L', DATE '1990-01-01', CURRENT_TIMESTAMP)""");
            long pasienId;
            try (ResultSet rs = c.createStatement().executeQuery(
                    "select id from pasien where nik = '3509010101019999'")) {
                assertTrue(rs.next());
                pasienId = rs.getLong(1);
            }

            String dasar = """
                    insert into antrean (kode_booking, nomor_antrean, angka_antrean, pasien_id,
                        poli_kode, tanggal, jenis_pasien, status, slot_aktif, dibuat_pada)
                    values ('%s', 'ZZZ-001', 1, %d, 'ZZZ', DATE '2026-12-08', 'UMUM', 'MENUNGGU', %d, CURRENT_TIMESTAMP)""";
            c.createStatement().execute(dasar.formatted("20261208ZZZ001", pasienId, 0));
            assertThrows(java.sql.SQLIntegrityConstraintViolationException.class,
                    () -> c.createStatement().execute(dasar.formatted("20261208ZZZ002", pasienId, 0)),
                    "dua antrean aktif untuk pasien/poli/tanggal yang sama harus ditolak database");
        }
    }
}
