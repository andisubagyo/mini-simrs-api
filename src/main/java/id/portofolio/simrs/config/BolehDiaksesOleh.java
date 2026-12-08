package id.portofolio.simrs.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Membatasi endpoint untuk peran tertentu, mis.
 * {@code @BolehDiaksesOleh({Peran.ADMIN})}. Diproses oleh {@link PeranFilter}
 * setelah autentikasi, sehingga identitas sudah tersedia.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface BolehDiaksesOleh {
    IdentitasPetugas.Peran[] value();
}
