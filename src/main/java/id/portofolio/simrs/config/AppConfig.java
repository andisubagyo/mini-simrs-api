package id.portofolio.simrs.config;

import id.portofolio.simrs.resource.AntreanResource;
import id.portofolio.simrs.resource.BpjsResource;
import id.portofolio.simrs.resource.FhirResource;
import id.portofolio.simrs.resource.JadwalResource;
import id.portofolio.simrs.resource.PasienResource;
import id.portofolio.simrs.resource.PendaftaranOnlineResource;
import id.portofolio.simrs.resource.PoliResource;
import id.portofolio.simrs.service.AntreanService;
import id.portofolio.simrs.service.AuditService;
import id.portofolio.simrs.service.Database;
import id.portofolio.simrs.service.PendaftaranOnlineService;
import id.portofolio.simrs.service.JadwalService;
import id.portofolio.simrs.service.KunjunganService;
import id.portofolio.simrs.service.PasienService;
import id.portofolio.simrs.service.PetugasService;
import id.portofolio.simrs.service.TagihanService;
import id.portofolio.simrs.service.VclaimClient;
import jakarta.inject.Singleton;
import org.glassfish.jersey.internal.inject.AbstractBinder;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.server.ServerProperties;

/** Pendaftaran resource, filter, error mapper, dan dependency injection (HK2). */
public class AppConfig extends ResourceConfig {

    public AppConfig(Database db, String apiKey) {
        this(db, apiKey, System.getenv().getOrDefault("JWT_SECRET", "rahasia-dev-jwt-jangan-dipakai-di-produksi"));
    }

    public AppConfig(Database db, String apiKey, String jwtSecret) {
        this(db, apiKey, jwtSecret, null);
    }

    private static VclaimService dariEnvironment() {
        String base = System.getenv("VCLAIM_BASE_URL");
        String consId = System.getenv("VCLAIM_CONS_ID");
        String secret = System.getenv("VCLAIM_SECRET");
        String userKey = System.getenv("VCLAIM_USER_KEY");
        if (base == null || base.isBlank() || consId == null || consId.isBlank()
                || secret == null || secret.isBlank() || userKey == null || userKey.isBlank()) {
            return new VclaimService(null);
        }
        return new VclaimService(new VclaimClient(base, consId, secret, userKey,
                java.time.Duration.ofSeconds(10)));
    }

    public AppConfig(Database db, String apiKey, String jwtSecret, VclaimService vclaim) {
        // null = pakai konfigurasi environment; VclaimService(null) eksplisit = belum dikonfigurasi.
        VclaimService vclaimDipasang = vclaim != null ? vclaim : dariEnvironment();
        packages("id.portofolio.simrs.resource");
        register(StatusResource.class);
        register(AuthResource.class);
        register(AuditResource.class);
        register(JadwalResource.class);
        register(JsonConfig.class);
        // Spesifikasi OpenAPI dibangkitkan dari resource di atas (tanpa kelas ini sendiri).
        register(new OpenApiConfig(java.util.List.of(
                PasienResource.class, AntreanResource.class, FhirResource.class,
                BpjsResource.class, PoliResource.class, JadwalResource.class, PendaftaranOnlineResource.class,
                StatusResource.class, AuthResource.class, AuditResource.class, OpenApiConfig.class)));

        AuthResource.TokenService token = new AuthResource.TokenService(jwtSecret, 8 * 3600);
        register(JejakFilter.class);
        register(new AuthFilter(apiKey, token, "openapi.json", "openapi.yaml"));
        register(PeranFilter.class);
        register(ErrorMappers.Bisnis.class);
        register(ErrorMappers.Validasi.class);
        register(ErrorMappers.JsonRusak.class);
        register(ErrorMappers.JsonTidakCocok.class);
        register(ErrorMappers.IntegritasData.class);
        register(ErrorMappers.Http.class);
        register(ErrorMappers.Umum.class);
        property(ServerProperties.BV_SEND_ERROR_IN_RESPONSE, true);

        register(new AbstractBinder() {
            @Override
            protected void configure() {
                bind(db).to(Database.class);
                bind(token).to(AuthResource.TokenService.class);
                bindAsContract(PasienService.class).in(Singleton.class);
                bindAsContract(AntreanService.class).in(Singleton.class);
                bindAsContract(AuditService.class).in(Singleton.class);
                bindAsContract(PetugasService.class).in(Singleton.class);
                bindAsContract(Idempotensi.class).in(Singleton.class);
                bindAsContract(JadwalService.class).in(Singleton.class);
                bindAsContract(PendaftaranOnlineService.class).in(Singleton.class);
                bindAsContract(KunjunganService.class).in(Singleton.class);
                bindAsContract(TagihanService.class).in(Singleton.class);
                bind(vclaimDipasang).to(VclaimService.class);
            }
        });
    }
}
