package id.portofolio.simrs.config;

import id.portofolio.simrs.service.AntreanService;
import id.portofolio.simrs.service.Database;
import id.portofolio.simrs.service.PasienService;
import jakarta.inject.Singleton;
import org.glassfish.jersey.internal.inject.AbstractBinder;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.server.ServerProperties;

/** Pendaftaran resource, filter, error mapper, dan dependency injection (HK2). */
public class AppConfig extends ResourceConfig {

    public AppConfig(Database db, String apiKey) {
        packages("id.portofolio.simrs.resource");
        register(StatusResource.class);
        register(JsonConfig.class);
        register(new ApiKeyFilter(apiKey));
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
                bindAsContract(PasienService.class).in(Singleton.class);
                bindAsContract(AntreanService.class).in(Singleton.class);
            }
        });
    }
}
