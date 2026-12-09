package id.portofolio.simrs.config;

/**
 * Identitas petugas yang sudah terautentikasi untuk satu request.
 * Dipakai filter dan resource; disimpan di Property request agar tidak bocor
 * antarke-thread.
 */
public record IdentitasPetugas(String username, String nama, Peran peran) {

    /** Peran petugas. ADMIN hanya untuk pengelola sistem, bukan layanan klinis. */
    public enum Peran {
        ADMIN, PENDAFTARAN, DOKTER, PERAWAT, MANAJEMEN
    }

    /** Peran yang boleh melihat data pasien apa adanya (NIK/BPJS tidak disamarkan). */
    public boolean bolehLihatPii() {
        return peran == Peran.ADMIN || peran == Peran.PENDAFTARAN
                || peran == Peran.DOKTER || peran == Peran.PERAWAT;
    }
}
