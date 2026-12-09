package id.portofolio.simrs.dev;

/**
 * Menjalankan gateway VClaim tiruan secara mandiri untuk demo lokal.
 * <pre>
 * mvn -q exec:java -Dexec.mainClass=id.portofolio.simrs.dev.JalankanGatewayVclaim
 * </pre>
 * Lalu jalankan aplikasi dengan:
 * <pre>
 * VCLAIM_BASE_URL=http://localhost:9100 VCLAIM_CONS_ID=12345 \
 * VCLAIM_SECRET=rahasia-vclaim VCLAIM_USER_KEY=kunci-pengguna mvn exec:java
 * </pre>
 */
public final class JalankanGatewayVclaim {

    private JalankanGatewayVclaim() { }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(env("PORT", "9100"));
        String consId = env("VCLAIM_CONS_ID", "12345");
        String secret = env("VCLAIM_SECRET", "rahasia-vclaim");
        String userKey = env("VCLAIM_USER_KEY", "kunci-pengguna");

        GatewayVclaimTiruan gateway = GatewayVclaimTiruan.mulai(port, consId, secret, userKey);
        Runtime.getRuntime().addShutdownHook(new Thread(gateway::close));

        System.out.printf("""
                ==============================================
                 Gateway VClaim TIRUAN berjalan (bukan BPJS sungguhan)
                 Base URL : http://localhost:%d
                 cons-id  : %s
                 user_key : %s
                 Uji: GET /Peserta/nokartu/0001234567890/tglSEP/2026-12-09
                 Tekan Ctrl+C untuk berhenti
                ==============================================%n""", port, consId, userKey);
        Thread.currentThread().join();
    }

    private static String env(String key, String def) {
        String v = System.getenv(key);
        return v == null || v.isBlank() ? def : v;
    }
}
