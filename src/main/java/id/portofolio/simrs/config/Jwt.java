package id.portofolio.simrs.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * JWT HS256 sederhana tanpa library tambahan (cukup untuk proyek ini).
 * <p>Payload hanya membawa username, nama, peran, dan waktu kedaluwarsa —
 * data pasien tidak pernah masuk token.</p>
 */
public final class Jwt {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String ALG = "HmacSHA256";

    private Jwt() { }

    public static String buat(IdentitasPetugas id, String rahasia, long umurDetik) {
        try {
            String header = b64(JSON.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
            long sekarang = Instant.now().getEpochSecond();
            Map<String, Object> klaim = new LinkedHashMap<>();
            klaim.put("sub", id.username());
            klaim.put("nama", id.nama());
            klaim.put("peran", id.peran().name());
            klaim.put("iat", sekarang);
            klaim.put("exp", sekarang + umurDetik);
            String payload = b64(JSON.writeValueAsBytes(klaim));
            String inti = header + "." + payload;
            return inti + "." + b64(hmac(inti, rahasia));
        } catch (Exception e) {
            throw new IllegalStateException("Gagal membuat token", e);
        }
    }

    /** Mengembalikan identitas bila token sah dan belum kedaluwarsa; null bila tidak. */
    public static IdentitasPetugas verifikasi(String token, String rahasia) {
        try {
            String[] bagian = token.split("\\.");
            if (bagian.length != 3) return null;

            String inti = bagian[0] + "." + bagian[1];
            byte[] tandaTangan = Base64.getUrlDecoder().decode(bagian[2]);
            if (!MessageDigest.isEqual(tandaTangan, hmac(inti, rahasia))) return null;

            Map<?, ?> klaim = JSON.readValue(Base64.getUrlDecoder().decode(bagian[1]), Map.class);
            long exp = ((Number) klaim.get("exp")).longValue();
            if (exp < Instant.now().getEpochSecond()) return null;

            return new IdentitasPetugas(
                    (String) klaim.get("sub"),
                    (String) klaim.get("nama"),
                    IdentitasPetugas.Peran.valueOf((String) klaim.get("peran")));
        } catch (Exception e) {
            return null; // token rusak, tanda tangan salah, atau bentuk tak terduga
        }
    }

    private static byte[] hmac(String inti, String rahasia) throws Exception {
        Mac mac = Mac.getInstance(ALG);
        mac.init(new SecretKeySpec(rahasia.getBytes(StandardCharsets.UTF_8), ALG));
        return mac.doFinal(inti.getBytes(StandardCharsets.UTF_8));
    }

    private static String b64(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
}
