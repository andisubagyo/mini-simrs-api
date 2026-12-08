package id.portofolio.simrs.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Klien BPJS VClaim.
 * <p>Kontrak yang ditiru (sesuai dokumentasi sandbox BPJS):
 * <ul>
 *   <li>header {@code X-cons-id}, {@code X-timestamp}, {@code X-signature},
 *       {@code user_key}; tanda tangan = Base64(HMAC-SHA256(consId + "&" + timestamp, secret));</li>
 *   <li>payload {@code response} terenkripsi AES-256-CBC dengan kunci
 *       hex(SHA-256(consId + secret + userKey)) — 32 byte pertama kunci, 16 byte
 *       pertama IV.</li>
 * </ul>
 * <p>Dengan konstruktor berparameter base URL, klien bisa diuji terhadap
 * gateway tiruan tanpa kredensial resmi. Di produksi cukup ganti base URL
 * (sandbox/produksi) dan kredensial dari environment.</p>
 */
public class VclaimClient {

    public record PesertaBpjs(String noKartu, String nama, LocalDate tanggalLahir,
                              String jenisKelamin, String statusPeserta) { }

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String baseUrl;
    private final String consId;
    private final String secret;
    private final String userKey;
    private final Duration batasWaktu;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();

    public VclaimClient(String baseUrl, String consId, String secret, String userKey, Duration batasWaktu) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.consId = consId;
        this.secret = secret;
        this.userKey = userKey;
        this.batasWaktu = batasWaktu;
        this.http = HttpClient.newBuilder().connectTimeout(batasWaktu).build();
    }

    /** GET /Peserta/nokartu/{noKartu}/tglSEP/{tanggal}; 404 bila peserta tidak ada. */
    public PesertaBpjs peserta(String noKartu, LocalDate tanggal) {
        String timestamp = ZonedDateTime.now(ZoneOffset.UTC).format(STAMP);
        String jalur = "/Peserta/nokartu/" + noKartu + "/tglSEP/" + tanggal;

        JsonNode root;
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + jalur))
                    .header("X-cons-id", consId)
                    .header("X-timestamp", timestamp)
                    .header("X-signature", tandaTangan(consId, timestamp, secret))
                    .header("user_key", userKey)
                    .timeout(batasWaktu)
                    .GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                throw ApiException.hulu("Gateway VClaim menolak permintaan (HTTP " + res.statusCode() + ")");
            }
            root = json.readTree(res.body());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.hulu("Gateway VClaim tidak dapat dihubungi: " + e.getMessage());
        }

        JsonNode meta = root.path("metaData");
        String kode = meta.path("code").asText();
        String pesan = meta.path("message").asText("");
        if ("201".equals(kode) || pesan.toLowerCase().contains("tidak ditemukan")) {
            throw ApiException.notFound("Peserta BPJS " + noKartu + " tidak ditemukan");
        }
        if (!"200".equals(kode)) {
            throw ApiException.hulu("VClaim: " + pesan + " (kode " + kode + ")");
        }

        JsonNode p = bacaPeserta(root.path("response").asText());
        return new PesertaBpjs(
                p.path("noKartu").asText(noKartu),
                p.path("nama").asText(null),
                LocalDate.parse(p.path("tglLahir").asText()),
                p.path("sex").asText(null),
                p.path("statusPeserta").path("keterangan").asText(null));
    }

    /** Payload respons terenkripsi; formatnya JSON berisi objek "peserta". */
    private JsonNode bacaPeserta(String terenkripsi) {
        try {
            String hex = hex(sha256((consId + secret + userKey).getBytes(StandardCharsets.UTF_8)));
            Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
            c.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(hex.substring(0, 32).getBytes(StandardCharsets.UTF_8), "AES"),
                    new IvParameterSpec(hex.substring(0, 16).getBytes(StandardCharsets.UTF_8)));
            byte[] polos = c.doFinal(Base64.getDecoder().decode(terenkripsi));
            return json.readTree(polos).path("peserta");
        } catch (Exception e) {
            throw ApiException.hulu("Respons VClaim tidak dapat didekripsi: " + e.getMessage());
        }
    }

    static String tandaTangan(String consId, String timestamp, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(
                    mac.doFinal((consId + "&" + timestamp).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Gagal membuat tanda tangan VClaim", e);
        }
    }

    private static byte[] sha256(byte[] isi) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(isi);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }
}
