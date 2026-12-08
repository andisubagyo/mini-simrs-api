package id.portofolio.simrs;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import id.portofolio.simrs.service.Database;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.glassfish.grizzly.http.server.HttpServer;
import org.junit.jupiter.api.*;

/**
 * /status adalah health check untuk monitoring. Ia harus melaporkan keadaan
 * database, bukan hanya "server hidup" — server yang hidup tapi tidak bisa
 * menjangkau database tidak boleh dianggap sehat.
 */
class StatusKesehatanTest {

    static final int PORT = 18085;

    @Test
    void statusMelaporkanDatabaseTerhubung() throws Exception {
        Database db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:health;DB_CLOSE_DELAY=-1"));
        HttpServer server = Main.start(PORT, db, "kunci");
        try {
            HttpResponse<String> r = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + PORT + "/api/status")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, r.statusCode());
            var body = new ObjectMapper().readTree(r.body());
            assertEquals("sehat", body.at("/response/database").asText());
            assertEquals("sehat", body.at("/response/status").asText());
        } finally {
            server.shutdownNow();
            db.close();
        }
    }

    @Test
    void statusMelaporkanDatabaseTerputus() throws Exception {
        Database db = new Database(Map.of("jakarta.persistence.jdbc.url", "jdbc:h2:mem:health2;DB_CLOSE_DELAY=-1"));
        HttpServer server = Main.start(PORT, db, "kunci");
        try {
            db.close(); // database mendadak tidak bisa dipakai
            HttpResponse<String> r = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + PORT + "/api/status")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(503, r.statusCode(), "health check gagal harus 503, bukan 200");
            assertEquals("terganggu",
                    new ObjectMapper().readTree(r.body()).at("/response/database").asText());
        } finally {
            server.shutdownNow();
        }
    }
}
