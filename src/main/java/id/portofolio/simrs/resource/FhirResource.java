package id.portofolio.simrs.resource;

import id.portofolio.simrs.config.BolehDiaksesOleh;
import id.portofolio.simrs.config.IdentitasPetugas;
import id.portofolio.simrs.entity.Pasien;
import id.portofolio.simrs.service.ApiException;
import id.portofolio.simrs.service.PasienService;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pintu interoperabilitas SATUSEHAT dalam format FHIR R4.
 * <p>FHIR sengaja memakai nama field dan tipe standar (mis. {@code gender}
 * bernilai male/female, bukan L/P) sehingga sistem lain bisa langsung
 * memahami data tanpa mempelajari skema internal kita.</p>
 *
 * <p>Data pasien adalah PII: endpoint ini hanya untuk peran yang boleh
 * melihat identitas lengkap, dan dibatasi pada operasi baca.</p>
 */
@Path("/fhir")
@Produces("application/fhir+json")
public class FhirResource {

    static final String SISTEM_NIK = "https://fhir.kemkes.go.id/id/nik";
    static final String SISTEM_BPJS = "https://fhir.kemkes.go.id/id/bpjs";

    @Inject
    PasienService pasienService;

    /**
     * GET /api/fhir/Patient/{noRm} -> resource Patient.
     * Peran klinis/administratif yang berhak melihat PII lengkap saja.
     */
    @GET
    @Path("/Patient/{noRm}")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN,
                       IdentitasPetugas.Peran.DOKTER, IdentitasPetugas.Peran.PERAWAT})
    public Map<String, Object> patient(@PathParam("noRm") String noRm) {
        try {
            return keFhir(pasienService.ambil(noRm));
        } catch (ApiException e) {
            throw new WebApplicationException(operationOutcome(e));
        }
    }

    /** GET /api/fhir/Patient?nama=Budi -> Bundle searchset. */
    @GET
    @Path("/Patient")
    @BolehDiaksesOleh({IdentitasPetugas.Peran.ADMIN, IdentitasPetugas.Peran.PENDAFTARAN,
                       IdentitasPetugas.Peran.DOKTER, IdentitasPetugas.Peran.PERAWAT})
    public Map<String, Object> cari(@QueryParam("nama") String nama) {
        List<Pasien> hasil = pasienService.cari(nama, 1, 100);
        List<Map<String, Object>> entries = new ArrayList<>();
        for (Pasien p : hasil) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("resource", keFhir(p));
            entries.add(entry);
        }
        Map<String, Object> bundle = new LinkedHashMap<>();
        bundle.put("resourceType", "Bundle");
        bundle.put("type", "searchset");
        bundle.put("total", entries.size());
        bundle.put("entry", entries);
        return bundle;
    }

    /** Pemetaan data internal ke resource Patient FHIR R4. */
    static Map<String, Object> keFhir(Pasien p) {
        Map<String, Object> resource = new LinkedHashMap<>();
        resource.put("resourceType", "Patient");
        resource.put("id", p.getNoRm());

        List<Map<String, Object>> identifier = new ArrayList<>();
        identifier.add(pengenal(SISTEM_NIK, p.getNikAsli()));
        if (p.getNoBpjsAsli() != null && !p.getNoBpjsAsli().isBlank()) {
            identifier.add(pengenal(SISTEM_BPJS, p.getNoBpjsAsli()));
        }
        resource.put("identifier", identifier);

        resource.put("name", List.of(Map.of("text", p.getNama())));
        resource.put("gender", switch (p.getJenisKelamin()) {
            case L -> "male";
            case P -> "female";
        });
        resource.put("birthDate", p.getTanggalLahir().toString());

        if (p.getAlamat() != null && !p.getAlamat().isBlank()) {
            resource.put("address", List.of(Map.of("text", p.getAlamat())));
        }
        if (p.getNoHp() != null && !p.getNoHp().isBlank()) {
            resource.put("telecom", List.of(Map.of("system", "phone", "value", p.getNoHp())));
        }
        resource.put("active", true);
        return resource;
    }

    private static Map<String, Object> pengenal(String system, String nilai) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("system", system);
        m.put("value", nilai);
        return m;
    }

    /** Error FHIR: OperationOutcome, bukan ApiResponse internal. */
    private static Response operationOutcome(ApiException e) {
        Map<String, Object> issue = new LinkedHashMap<>();
        issue.put("severity", "error");
        issue.put("code", e.getStatus() == 404 ? "not-found" : "processing");
        issue.put("diagnostics", e.getMessage());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("resourceType", "OperationOutcome");
        body.put("issue", List.of(issue));
        return Response.status(e.getStatus()).type("application/fhir+json").entity(body).build();
    }
}
