package id.portofolio.simrs.config;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.JsonMappingException;
import id.portofolio.simrs.dto.ApiResponse;
import jakarta.annotation.Priority;
import id.portofolio.simrs.service.ApiException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/** Mengubah semua jenis error menjadi JSON dengan format yang sama. */
public final class ErrorMappers {

    private ErrorMappers() { }

    static Response json(int code, String message) {
        return Response.status(code).type(MediaType.APPLICATION_JSON)
                .entity(ApiResponse.error(code, message)).build();
    }

    @Provider
    public static class Bisnis implements ExceptionMapper<ApiException> {
        @Override
        public Response toResponse(ApiException e) {
            return json(e.getStatus(), e.getMessage());
        }
    }

    @Provider
    public static class Validasi implements ExceptionMapper<ConstraintViolationException> {
        @Override
        public Response toResponse(ConstraintViolationException e) {
            String pesan = e.getConstraintViolations().stream()
                    .map(ConstraintViolation::getMessage)
                    .sorted()
                    .collect(Collectors.joining("; "));
            return json(400, pesan);
        }
    }

    /*
     * Jersey sudah punya mapper bawaan untuk JsonParseException & JsonMappingException
     * (keluarannya teks biasa). @Priority(1) membuat mapper kita yang dipakai.
     */
    @Provider
    @Priority(1)
    public static class JsonRusak implements ExceptionMapper<JsonParseException> {
        @Override
        public Response toResponse(JsonParseException e) {
            return json(400, "Format JSON tidak valid: " + e.getOriginalMessage());
        }
    }

    @Provider
    @Priority(1)
    public static class JsonTidakCocok implements ExceptionMapper<JsonMappingException> {
        @Override
        public Response toResponse(JsonMappingException e) {
            String field = e.getPath().isEmpty() ? "" : " pada field '" + e.getPath().get(0).getFieldName() + "'";
            return json(400, "Nilai tidak valid" + field + ". Periksa format data (tanggal yyyy-MM-dd, enum huruf kapital)");
        }
    }

    @Provider
    public static class Http implements ExceptionMapper<WebApplicationException> {
        @Override
        public Response toResponse(WebApplicationException e) {
            int code = e.getResponse().getStatus();
            String pesan = switch (code) {
                case 404 -> "Endpoint tidak ditemukan";
                case 405 -> "Method HTTP tidak diizinkan untuk endpoint ini";
                case 415 -> "Content-Type harus application/json";
                default -> e.getMessage();
            };
            return json(code, pesan);
        }
    }

    @Provider
    public static class Umum implements ExceptionMapper<Exception> {
        private static final Logger LOG = Logger.getLogger(Umum.class.getName());

        @Override
        public Response toResponse(Exception e) {
            LOG.log(Level.SEVERE, "Error tak terduga", e);
            return json(500, "Terjadi kesalahan pada server");
        }
    }
}
