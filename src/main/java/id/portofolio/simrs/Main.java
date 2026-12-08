package id.portofolio.simrs;

import id.portofolio.simrs.config.AbaikanUpgradeH2c;
import id.portofolio.simrs.config.AppConfig;
import id.portofolio.simrs.service.DataAwal;
import id.portofolio.simrs.service.Database;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import org.glassfish.grizzly.http.server.CLStaticHttpHandler;
import org.glassfish.grizzly.http.server.HttpServer;
import org.glassfish.jersey.grizzly2.httpserver.GrizzlyHttpServerFactory;

public class Main {

    public static HttpServer start(int port, Database db, String apiKey) {
        DataAwal.isi(db);
        URI base = URI.create("http://0.0.0.0:" + port + "/api/");
        HttpServer server = GrizzlyHttpServerFactory.createHttpServer(base, new AppConfig(db, apiKey), false);
        server.getListeners().forEach(l -> l.registerAddOn(new AbaikanUpgradeH2c()));
        // Halaman demo (src/main/resources/web) di "/", API tetap di "/api".
        server.getServerConfiguration().addHttpHandler(
                new CLStaticHttpHandler(Main.class.getClassLoader(), "web/"), "/");
        try {
            server.start();
        } catch (IOException e) {
            server.shutdownNow();
            throw new UncheckedIOException("Gagal menjalankan server di port " + port, e);
        }
        return server;
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(env("PORT", "8080"));
        String apiKey = env("API_KEY", "rahasia-dev");
        Database db = new Database();
        HttpServer server = start(port, db, apiKey);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.shutdownNow();
            db.close();
        }));

        System.out.println("""
                ==============================================
                 Mini SIMRS REST API berjalan
                 Demo web : http://localhost:%1$d/
                 Base URL : http://localhost:%1$d/api
                 API Key  : kirim header X-Api-Key: %2$s
                 Tekan Ctrl+C untuk berhenti
                ==============================================""".formatted(port, apiKey));
        Thread.currentThread().join();
    }

    private static String env(String key, String def) {
        String v = System.getenv(key);
        return v == null || v.isBlank() ? def : v;
    }
}
