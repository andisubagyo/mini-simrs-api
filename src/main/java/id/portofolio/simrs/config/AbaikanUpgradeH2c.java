package id.portofolio.simrs.config;

import java.io.IOException;
import org.glassfish.grizzly.filterchain.BaseFilter;
import org.glassfish.grizzly.filterchain.FilterChainBuilder;
import org.glassfish.grizzly.filterchain.FilterChainContext;
import org.glassfish.grizzly.filterchain.FilterChainEvent;
import org.glassfish.grizzly.filterchain.NextAction;
import org.glassfish.grizzly.http.HttpEvents;
import org.glassfish.grizzly.http.HttpServerFilter;
import org.glassfish.grizzly.http.server.AddOn;
import org.glassfish.grizzly.http.server.NetworkListener;

/**
 * Klien seperti java.net.http.HttpClient mengirim "Upgrade: h2c" untuk menawarkan HTTP/2.
 * Grizzly lalu mengabaikan Content-Length, sehingga pembacaan body POST/PATCH menggantung
 * sampai timeout. Server ini hanya melayani HTTP/1.1, jadi tawaran h2c diabaikan.
 */
public class AbaikanUpgradeH2c implements AddOn {

    @Override
    public void setup(NetworkListener listener, FilterChainBuilder builder) {
        int posisi = builder.indexOfType(HttpServerFilter.class) + 1;
        builder.add(posisi, new BaseFilter() {
            @Override
            public NextAction handleEvent(FilterChainContext ctx, FilterChainEvent event) throws IOException {
                if (event instanceof HttpEvents.IncomingHttpUpgradeEvent upgrade
                        && "h2c".equalsIgnoreCase(upgrade.getHttpHeader().getUpgrade())) {
                    upgrade.getHttpHeader().setIgnoreContentModifiers(false);
                }
                return ctx.getInvokeAction();
            }
        });
    }
}
