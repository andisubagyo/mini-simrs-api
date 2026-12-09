package id.portofolio.simrs.resource;

import id.portofolio.simrs.config.BolehDiaksesOleh;
import id.portofolio.simrs.config.IdentitasPetugas;
import id.portofolio.simrs.config.VclaimService;
import id.portofolio.simrs.dto.ApiResponse;
import id.portofolio.simrs.service.ApiException;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Pemeriksaan kepesertaan BPJS lewat VClaim (Antrean Online / Mobile JKN).
 * <p>Endpoint ini memvalidasi nomor kartu sebelum pasien JKN didaftarkan,
 * sehingga petugas tahu sejak awal bila kartu tidak aktif.</p>
 */
@Path("/bpjs")
@Produces(MediaType.APPLICATION_JSON)
public class BpjsResource {

    @Inject
    VclaimService vclaim;

    /**
     * GET /api/bpjs/peserta/{noKartu}?tanggal=2026-12-09
     * Tanggal = tanggal SEP/kunjungan; dipakai VClaim untuk memilih kepesertaan yang berlaku.
     */
    @GET
    @Path("/peserta/{noKartu}")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN})
    public ApiResponse<VclaimService.PesertaResponse> peserta(
            @PathParam("noKartu") String noKartu,
            @QueryParam("tanggal") String tanggal) {
        return ApiResponse.ok(vclaim.peserta(noKartu, parseTanggal(tanggal)));
    }

    private static LocalDate parseTanggal(String s) {
        if (s == null || s.isBlank()) return LocalDate.now();
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("Format tanggal harus yyyy-MM-dd");
        }
    }
}
