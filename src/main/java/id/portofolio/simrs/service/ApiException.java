package id.portofolio.simrs.service;

/** Error bisnis yang akan diubah menjadi respons HTTP dengan kode tertentu. */
public class ApiException extends RuntimeException {

    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int getStatus() { return status; }

    public static ApiException notFound(String msg) { return new ApiException(404, msg); }
    public static ApiException conflict(String msg) { return new ApiException(409, msg); }
    public static ApiException badRequest(String msg) { return new ApiException(400, msg); }
    public static ApiException forbidden(String msg) { return new ApiException(403, msg); }

    /** Masalah di sistem hulu (mis. gateway eksternal menolak/tidak terjangkau). */
    public static ApiException hulu(String msg) { return new ApiException(502, msg); }

    public static ApiException layananBelumSiap(String msg) { return new ApiException(503, msg); }
}
