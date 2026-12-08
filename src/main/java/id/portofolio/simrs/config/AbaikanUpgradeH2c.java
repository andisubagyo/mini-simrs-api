package id.portofolio.simrs.config;

import java.io.IOException;
import org.glassfish.grizzly.filterchain.BaseFilter;
import org.glassfish.grizzly.filterchain.FilterChainBuilder;
import org.glassfish.grizzly.filterchain.FilterChainContext;
import org.glassfish.grizzly.filterchain.FilterChainEvent;
import org.glassfish.grizzly.filterchain.NextAction;
import org.glassfish.grizzly.http.HttpEvents;
import org.glassfish.grizzly.http.HttpHeader;
import org.glassfish.grizzly.http.HttpServerFilter;
import org.glassfish.grizzly.http.server.AddOn;
import org.glassfish.grizzly.http.server.NetworkListener;

/**
 * Klien seperti java.net.http.HttpClient mengirim "Upgrade: h2c" untuk menawarkan HTTP/2.
 * Server ini hanya melayani HTTP/1.1.
 * <p>Bila tawaran h2c dibiarkan, Grizzly memperlakukannya sebagai upgrade dan
 * memutus koneksi (atau mengabaikan Content-Length sehingga body POST/PATCH
 * menggantung). Di sini tawaran itu dibatalkan: header {@code Upgrade} dan
 * {@code HTTP2-Settings} dibuang, dan {@code Connection} diubah menjadi
 * {@code keep-alive} agar koneksi tetap bisa dipakai untuk request berikutnya.</p>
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
                    HttpHeader permintaan = upgrade.getHttpHeader();
                    permintaan.setUpgrade(null);
                    permintaan.getHeaders().removeHeader("Upgrade");
                    permintaan.getHeaders().removeHeader("HTTP2-Settings");
                    permintaan.setHeader("Connection", "keep-alive");
                    permintaan.setIgnoreContentModifiers(false);
                }
                return ctx.getInvokeAction();
            }
        });
    }
}
