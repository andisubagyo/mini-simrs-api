package id.portofolio.simrs.dev;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Gateway BPJS VClaim tiruan untuk pengembangan dan pengujian lokal.
 * <p>Meniru kontrak sandbox: memeriksa {@code X-cons-id}, {@code X-timestamp},
 * {@code X-signature}, {@code user_key}, lalu membalas payload terenkripsi
 * AES-256-CBC. Dengan ini alur integrasi bisa dijalankan tanpa kredensial
 * resmi; mengganti base URL ke sandbox BPJS tidak mengubah kode klien.</p>
 *
 * <p>Jalankan mandiri: {@code mvn -q exec:java -Dexec.mainClass=id.portofolio.simrs.dev.JalankanGatewayVclaim}</p>
 */
public final class GatewayVclaimTiruan implements AutoCloseable {

    /** Ringkasan permintaan terakhir, berguna untuk tes dan debugging. */
    public record Pemeriksaan(String consId, String timestamp, String userKey,
                              boolean tandaTanganSah, String jalur) { }

    private final HttpServer server;
    private final AtomicReference<Pemeriksaan> terakhir = new AtomicReference<>(new Pemeriksaan("", "", "", false, ""));
    private final String consId;
    private final String secret;
    private final String userKey;

    private GatewayVclaimTiruan(HttpServer server, String consId, String secret, String userKey) {
        this.server = server;
        this.consId = consId;
        this.secret = secret;
        this.userKey = userKey;
    }

    public static GatewayVclaimTiruan mulai(int port, String consId, String secret, String userKey) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        GatewayVclaimTiruan g = new GatewayVclaimTiruan(server, consId, secret, userKey);
        server.createContext("/", g::layani);
        server.start();
        return g;
    }

    public Pemeriksaan terakhir() {
        return terakhir.get();
    }

    private void layani(HttpExchange ex) throws IOException {
        String jalur = ex.getRequestURI().getPath();
        String cons = ex.getRequestHeaders().getFirst("X-cons-id");
        String timestamp = ex.getRequestHeaders().getFirst("X-timestamp");
        String signature = ex.getRequestHeaders().getFirst("X-signature");
        String user = ex.getRequestHeaders().getFirst("user_key");
        boolean sah = consId.equals(cons) && userKey.equals(user)
                && timestamp != null && signature != null
                && signature.equals(tandaTangan(cons, timestamp, secret));
        terakhir.set(new Pemeriksaan(cons, timestamp, user, sah, jalur));

        ex.getResponseHeaders().add("Content-Type", "application/json");
        if (!jalur.startsWith("/Peserta/nokartu/")) {
            balas(ex, 404, "{\"metaData\":{\"code\":\"404\",\"message\":\"Jalur tidak dikenal\"}}");
            return;
        }
        if (!sah) {
            balas(ex, 401, "{\"metaData\":{\"code\":\"401\",\"message\":\"Signature tidak valid\"}}");
            return;
        }

        String noKartu = jalur.split("/")[3];
        if (noKartu.equals("0000000000000")) {
            balas(ex, 200, "{\"metaData\":{\"code\":\"201\",\"message\":\"Peserta tidak ditemukan\"}}");
            return;
        }

        String peserta = """
                {"peserta":{"noKartu":"%s","nama":"Budi Peserta","tglLahir":"1990-05-17",
                 "sex":"L","statusPeserta":{"keterangan":"AKTIF"}}}""".formatted(noKartu);
        balas(ex, 200, "{\"metaData\":{\"code\":\"200\",\"message\":\"OK\"},\"response\":\"%s\"}"
                .formatted(enkripsi(peserta, consId, secret, userKey)));
    }

    private static void balas(HttpExchange ex, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }

    /** Base64(HMAC-SHA256(consId + "&" + timestamp, secret)). */
    static String tandaTangan(String consId, String timestamp, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(
                    mac.doFinal((consId + "&" + timestamp).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** AES-256-CBC dengan kunci hex(SHA-256(consId+secret+userKey)). */
    static String enkripsi(String plain, String consId, String secret, String userKey) {
        try {
            String hex = hex(MessageDigest.getInstance("SHA-256")
                    .digest((consId + secret + userKey).getBytes(StandardCharsets.UTF_8)));
            Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
            c.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(hex.substring(0, 32).getBytes(StandardCharsets.UTF_8), "AES"),
                    new IvParameterSpec(hex.substring(0, 16).getBytes(StandardCharsets.UTF_8)));
            return Base64.getEncoder().encodeToString(c.doFinal(plain.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
