package id.portofolio.simrs.config;

import id.portofolio.simrs.service.ApiException;
import id.portofolio.simrs.service.VclaimClient;
import jakarta.inject.Inject;

/**
 * Jembatan antara endpoint dan {@link VclaimClient}.
 * <p>Bila kredensial VClaim belum diatur (mode demo/uji lokal), endpoint
 * memberi 503 yang jelas, bukan gagal dengan pesan kriptografi membingungkan.</p>
 */
public class VclaimService {

    /** Bentuk respons yang ramah untuk aplikasi pemanggil. */
    public record PesertaResponse(String noKartu, String nama, String tanggalLahir,
                                  String jenisKelamin, String statusPeserta) { }

    private final VclaimClient klien;

    @Inject
    public VclaimService(VclaimClient klien) {
        this.klien = klien;
    }

    public boolean terkonfigurasi() {
        return klien != null;
    }

    public PesertaResponse peserta(String noKartu, java.time.LocalDate tanggal) {
        if (klien == null) {
            throw ApiException.layananBelumSiap(
                    "Integrasi BPJS VClaim belum dikonfigurasi. Set VCLAIM_BASE_URL, VCLAIM_CONS_ID, "
                            + "VCLAIM_SECRET, dan VCLAIM_USER_KEY.");
        }
        VclaimClient.PesertaBpjs p = klien.peserta(noKartu, tanggal);
        return new PesertaResponse(p.noKartu(), p.nama(),
                p.tanggalLahir() == null ? null : p.tanggalLahir().toString(),
                p.jenisKelamin(), p.statusPeserta());
    }
}
