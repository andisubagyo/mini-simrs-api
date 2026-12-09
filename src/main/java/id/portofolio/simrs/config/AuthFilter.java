package id.portofolio.simrs.config;

import id.portofolio.simrs.dto.ApiResponse;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import java.util.Set;

/**
 * Autentikasi dua jalur:
 * <ul>
 *   <li><b>Bearer JWT</b> — petugas manusia. Identitasnya disimpan untuk audit dan RBAC.</li>
 *   <li><b>X-Api-Key</b> — integrasi mesin-ke-mesin. Diperlakukan sebagai aktor "sistem".</li>
 * </ul>
 * Tanpa keduanya: 401.
 */
@Priority(Priorities.AUTHENTICATION)
public class AuthFilter implements ContainerRequestFilter {

    public static final String HEADER_API_KEY = "X-Api-Key";
    static final String PROPERTY_IDENTITAS = "identitasPetugas";

    /** Path yang boleh diakses tanpa kredensial apa pun. */
    private static final Set<String> PUBLIK = Set.of("status", "auth/login",
            "openapi.json", "openapi.yaml");

    private final String apiKey;
    private final AuthResource.TokenService token;
    private final Set<String> publik;

    /**
     * @param publikTambahan path tambahan yang boleh dibuka tanpa kredensial,
     *                       mis. berkas spesifikasi OpenAPI
     */
    public AuthFilter(String apiKey, AuthResource.TokenService token, String... publikTambahan) {
        this.apiKey = apiKey;
        this.token = token;
        this.publik = new java.util.HashSet<>(PUBLIK);
        this.publik.addAll(java.util.List.of(publikTambahan));
    }

    /**
     * Endpoint pendaftaran online yang publik: ajukan (POST), opsi sesi, dan cek status per kode.
     * Daftar permintaan, konfirmasi, dan tolak tetap butuh kredensial.
     */
    static boolean publikMethodPath(String method, String path) {
        final String dasar = "pendaftaran-online/";
        if ("POST".equals(method)) return path.equals("pendaftaran-online");
        if (!"GET".equals(method)) return false;
        return path.equals("pendaftaran-online/opsi")
                || (path.startsWith(dasar) && path.indexOf('/', dasar.length()) < 0);
    }

    /** Path publik efektif setelah penggabungan. */
    java.util.Set<String> publik() {
        return java.util.Set.copyOf(publik);
    }

    @Override
    public void filter(ContainerRequestContext ctx) {
        String path = ctx.getUriInfo().getPath().replaceFirst("^/+", "").replaceFirst("/+$", "");
        if (publik.contains(path) || publikMethodPath(ctx.getMethod(), path)) return;

        IdentitasPetugas id = dariBearer(ctx);
        boolean mesin = id == null && String.valueOf(apiKey).equals(ctx.getHeaderString(HEADER_API_KEY));

        if (id == null && !mesin) {
            ctx.abortWith(Response.status(401).type(MediaType.APPLICATION_JSON)
                    .entity(ApiResponse.error(401,
                            "Butuh token Bearer yang sah (login) atau header " + HEADER_API_KEY))
                    .build());
            return;
        }
        if (mesin) id = new IdentitasPetugas("sistem", "Integrasi Mesin", IdentitasPetugas.Peran.ADMIN);

        ctx.setProperty(PROPERTY_IDENTITAS, id);
        pasangSecurityContext(ctx, id);
    }

    private IdentitasPetugas dariBearer(ContainerRequestContext ctx) {
        String auth = ctx.getHeaderString("Authorization");
        if (auth == null || !auth.regionMatches(true, 0, "Bearer ", 0, 7)) return null;
        return Jwt.verifikasi(auth.substring(7).trim(), token.rahasia());
    }

    private static void pasangSecurityContext(ContainerRequestContext ctx, IdentitasPetugas id) {
        SecurityContext asli = ctx.getSecurityContext();
        ctx.setSecurityContext(new SecurityContext() {
            @Override public java.security.Principal getUserPrincipal() {
                return () -> id.username();
            }
            @Override public boolean isUserInRole(String peran) {
                return id.peran().name().equals(peran);
            }
            @Override public boolean isSecure() { return asli.isSecure(); }
            @Override public String getAuthenticationScheme() { return "Bearer"; }
        });
    }

    /** Identitas untuk request ini; dipanggil resource setelah filter berjalan. */
    public static IdentitasPetugas identitas(ContainerRequestContext ctx) {
        return (IdentitasPetugas) ctx.getProperty(PROPERTY_IDENTITAS);
    }
}
