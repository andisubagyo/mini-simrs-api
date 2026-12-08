package id.portofolio.simrs.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Format respons seragam, meniru gaya web service BPJS:
 * { "metadata": { "code": 200, "message": "OK" }, "response": { ... } }
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(Metadata metadata, T response) {

    public record Metadata(int code, String message) { }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(new Metadata(200, "OK"), data);
    }

    public static <T> ApiResponse<T> created(T data) {
        return new ApiResponse<>(new Metadata(201, "Data berhasil dibuat"), data);
    }

    public static ApiResponse<Object> error(int code, String message) {
        return new ApiResponse<>(new Metadata(code, message), null);
    }
}
