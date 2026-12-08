package id.portofolio.simrs.service;

import id.portofolio.simrs.config.IdentitasPetugas;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Daftar petugas dan pemeriksaan kata sandi.
 * <p>Untuk proyek ini daftar petugas dibuat di kode (bukan tabel) agar fokusnya
 * pada alur autentikasi; kata sandi tetap disimpan sebagai hash PBKDF2, bukan teks
 * biasa, sehingga polanya sama seperti bila nanti pindah ke tabel database.</p>
 */
public class PetugasService {

    private record Akun(IdentitasPetugas identitas, byte[] garam, byte[] hash) { }

    private static final int ITERASI = 120_000;

    private static final List<Akun> AKUN = List.of(
            akun("admin", "Administrator", IdentitasPetugas.Peran.ADMIN, "admin123"),
            akun("pendaftaran", "Petugas Pendaftaran", IdentitasPetugas.Peran.PENDAFTARAN, "pendaftaran123"),
            akun("dokter", "dr. Rina", IdentitasPetugas.Peran.DOKTER, "dokter123"),
            akun("perawat", "Ns. Dewi", IdentitasPetugas.Peran.PERAWAT, "perawat123"),
            akun("manajemen", "Manajer RS", IdentitasPetugas.Peran.MANAJEMEN, "manajemen123"));

    /** Cocokkan kredensial; null bila tidak cocok (pesan error disamakan agar tidak membocorkan username). */
    public IdentitasPetugas masuk(String username, String password) {
        return AKUN.stream()
                .filter(a -> a.identitas().username().equals(username))
                .filter(a -> cocok(password, a.garam(), a.hash()))
                .map(Akun::identitas)
                .findFirst()
                .orElse(null);
    }

    private static boolean cocok(String password, byte[] garam, byte[] hash) {
        return MessageDigest.isEqual(hash(password.toCharArray(), garam), hash);
    }

    private static Akun akun(String username, String nama, IdentitasPetugas.Peran peran, String sandi) {
        byte[] garam = ("garam-" + username).getBytes(StandardCharsets.UTF_8);
        return new Akun(new IdentitasPetugas(username, nama, peran), garam, hash(sandi.toCharArray(), garam));
    }

    private static byte[] hash(char[] sandi, byte[] garam) {
        try {
            PBEKeySpec spec = new PBEKeySpec(sandi, garam, ITERASI, 256);
            try {
                return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            } finally {
                spec.clearPassword();
            }
        } catch (Exception e) {
            throw new IllegalStateException("Tidak bisa memproses kata sandi", e);
        }
    }

    /** Representasi aman untuk log/dokumentasi, tidak pernah berisi sandi. */
    static String b64(byte[] b) {
        return Base64.getEncoder().encodeToString(b);
    }
}
