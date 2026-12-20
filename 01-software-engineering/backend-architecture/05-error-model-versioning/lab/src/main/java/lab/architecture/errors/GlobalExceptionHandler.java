package lab.architecture.errors;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * MỘT chỗ duy nhất quyết định "exception nào → status nào, type nào, body nào".
 *
 * Kế thừa ResponseEntityExceptionHandler để mọi exception của chính Spring MVC (405, 415, 404 route lạ,
 * thiếu tham số…) cũng ra Problem Details — client chỉ phải hiểu MỘT định dạng lỗi.
 * Mọi đường đi đều qua handleExceptionInternal → thêm traceId ở một chỗ.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Một lỗi cụ thể. Theo ví dụ trong RFC 9457 §3: "detail" + "pointer" (JSON Pointer dạng fragment "#/a/0/b")
     * cho lỗi trong body; "parameter" cho query/header; "code" = tên constraint — ổn định, client dựa vào nó.
     * Cố ý KHÔNG trả rejectedValue: có thể là mật khẩu, số thẻ, PII.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Violation(String pointer, String parameter, String code, String detail) {
    }

    // ------------------------------------------------------------------ 400: @Valid @RequestBody
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        List<Violation> errors = new ArrayList<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            errors.add(new Violation(toPointer(fe.getField()), null, fe.getCode(), fe.getDefaultMessage()));
        }
        for (ObjectError ge : ex.getBindingResult().getGlobalErrors()) {      // constraint cấp class (cross-field)
            errors.add(new Violation("#", null, ge.getCode(), ge.getDefaultMessage()));
        }
        errors.sort(Comparator.comparing(Violation::pointer).thenComparing(Violation::code));
        return handleExceptionInternal(ex, validationProblem(errors), headers, status, request);
    }

    // ------------------------------------------------------------------ 400: constraint trên @RequestParam/@PathVariable/@RequestHeader
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
                                                                            HttpHeaders headers, HttpStatusCode status,
                                                                            WebRequest request) {
        List<Violation> errors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(r -> {
            String name = r.getMethodParameter().getParameterName();
            for (MessageSourceResolvable err : r.getResolvableErrors()) {
                String[] codes = err.getCodes();                              // vd. [Max.list.limit, Max.limit, Max.int, Max]
                String code = codes == null || codes.length == 0 ? "Invalid" : codes[codes.length - 1];
                errors.add(new Violation(null, name, code, err.getDefaultMessage()));
            }
        });
        return handleExceptionInternal(ex, validationProblem(errors), headers, status, request);
    }

    // ------------------------------------------------------------------ 400: JSON hỏng hoặc sai kiểu
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        // Sai kiểu ở một trường cụ thể ("quantity": "two") → vẫn là lỗi validation, chỉ đúng trường đó
        if (ex.getCause() instanceof MismatchedInputException mie && !mie.getPath().isEmpty()) {
            String detail = "giá trị sai kiểu, cần " + describe(mie);
            String code = mie instanceof InvalidFormatException ? "InvalidFormat" : "TypeMismatch";
            return handleExceptionInternal(ex,
                    validationProblem(List.of(new Violation(toPointer(mie.getPath()), null, code, detail))),
                    headers, status, request);
        }
        // JSON không parse được. KHÔNG đưa ex.getMessage() ra ngoài: nó chứa tên class Java, vị trí byte, nội dung body.
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, ProblemTypes.MALFORMED_REQUEST, "Request không đọc được",
                "Body không phải JSON hợp lệ hoặc bị thiếu");
        return handleExceptionInternal(ex, pd, headers, status, request);
    }

    // ------------------------------------------------------------------ exception nghiệp vụ
    @ExceptionHandler(OrderNotFoundException.class)
    ResponseEntity<Object> notFound(OrderNotFoundException ex, WebRequest request) {
        ProblemDetail pd = problem(HttpStatus.NOT_FOUND, ProblemTypes.ORDER_NOT_FOUND, "Không tìm thấy đơn hàng",
                "Không có đơn " + ex.orderId);
        return handleExceptionInternal(ex, pd, new HttpHeaders(), HttpStatus.NOT_FOUND, request);
    }

    @ExceptionHandler(UnknownProductException.class)
    ResponseEntity<Object> unknownProduct(UnknownProductException ex, WebRequest request) {
        ProblemDetail pd = problem(HttpStatus.UNPROCESSABLE_ENTITY, ProblemTypes.UNKNOWN_PRODUCT,
                "Sản phẩm không tồn tại", "Không có sản phẩm " + ex.sku);
        pd.setProperty("sku", ex.sku);
        return handleExceptionInternal(ex, pd, new HttpHeaders(), HttpStatus.UNPROCESSABLE_ENTITY, request);
    }

    @ExceptionHandler(InsufficientStockException.class)
    ResponseEntity<Object> insufficientStock(InsufficientStockException ex, WebRequest request) {
        ProblemDetail pd = problem(HttpStatus.UNPROCESSABLE_ENTITY, ProblemTypes.INSUFFICIENT_STOCK,
                "Không đủ hàng", "Sản phẩm " + ex.sku + " chỉ còn " + ex.available + ", yêu cầu " + ex.requested);
        // Extension member: dữ liệu để client TỰ xử lý (gợi ý "chỉ còn 3, đặt 3?") thay vì parse câu chữ
        pd.setProperty("sku", ex.sku);
        pd.setProperty("requested", ex.requested);
        pd.setProperty("available", ex.available);
        return handleExceptionInternal(ex, pd, new HttpHeaders(), HttpStatus.UNPROCESSABLE_ENTITY, request);
    }

    @ExceptionHandler(UnsupportedApiVersionException.class)
    ResponseEntity<Object> unsupportedVersion(UnsupportedApiVersionException ex, WebRequest request) {
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, ProblemTypes.UNSUPPORTED_API_VERSION,
                "Phiên bản API không được hỗ trợ", ex.getMessage());
        pd.setProperty("supportedVersions", ex.supported);
        return handleExceptionInternal(ex, pd, new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(NotRepresentableException.class)
    ResponseEntity<Object> notRepresentable(NotRepresentableException ex, WebRequest request) {
        ProblemDetail pd = problem(HttpStatus.NOT_ACCEPTABLE, ProblemTypes.NOT_REPRESENTABLE,
                "Không biểu diễn được ở phiên bản này",
                "Đơn " + ex.orderId + " không biểu diễn được ở API v" + ex.version + "; dùng " + ex.successor);
        pd.setProperty("successor", ex.successor);
        HttpHeaders h = new HttpHeaders();
        h.add(HttpHeaders.LINK, "<" + ex.successor + ">; rel=\"successor-version\"");
        return handleExceptionInternal(ex, pd, h, HttpStatus.NOT_ACCEPTABLE, request);
    }

    // ------------------------------------------------------------------ 503: lỗi tạm thời → nói cho client biết khi nào thử lại
    @ExceptionHandler(DependencyUnavailableException.class)
    ResponseEntity<Object> unavailable(DependencyUnavailableException ex, WebRequest request) {
        ProblemDetail pd = problem(HttpStatus.SERVICE_UNAVAILABLE, ProblemTypes.DEPENDENCY_UNAVAILABLE,
                "Tạm thời không xử lý được", "Hệ thống tạm thời gián đoạn, thử lại sau " + ex.retryAfterSeconds + " giây");
        // Tên dependency nội bộ (pricing-service) chỉ ghi log, không đưa ra ngoài
        log.warn("dependency {} unavailable", ex.dependency);
        HttpHeaders h = new HttpHeaders();
        h.set(HttpHeaders.RETRY_AFTER, String.valueOf(ex.retryAfterSeconds));
        return handleExceptionInternal(ex, pd, h, HttpStatus.SERVICE_UNAVAILABLE, request);
    }

    // ------------------------------------------------------------------ 500: lưới an toàn cuối cùng
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception ex, WebRequest request) {
        // Toàn bộ chi tiết vào LOG (kèm traceId qua MDC); ra ngoài chỉ một câu chung + traceId để đối chiếu
        log.error("unhandled exception", ex);
        ProblemDetail pd = problem(HttpStatus.INTERNAL_SERVER_ERROR, ProblemTypes.INTERNAL, "Lỗi hệ thống",
                "Đã có lỗi không mong đợi. Gửi traceId cho bộ phận hỗ trợ nếu lỗi lặp lại.");
        return handleExceptionInternal(ex, pd, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    // ------------------------------------------------------------------ điểm hội tụ
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        // Exception của chính Spring (404 route lạ, 405…) đi vào đây với body = null; super mới dựng ProblemDetail.
        // Vì vậy gắn traceId SAU khi gọi super, không phải trước.
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail pd) {
            Object traceId = request.getAttribute(RequestIdFilter.ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
            if (traceId != null) pd.setProperty("traceId", traceId);
        }
        return response;
    }

    // ------------------------------------------------------------------ helpers
    private static ProblemDetail validationProblem(List<Violation> errors) {
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, ProblemTypes.VALIDATION, "Dữ liệu không hợp lệ",
                errors.size() + " lỗi dữ liệu — xem 'errors'");
        pd.setProperty("errors", errors);
        return pd;
    }

    private static ProblemDetail problem(HttpStatus status, URI type, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(type);
        pd.setTitle(title);
        return pd;
    }

    /** "lines[0].quantity" → "#/lines/0/quantity" (JSON Pointer, RFC 6901, dạng URI fragment). */
    static String toPointer(String beanPath) {
        String p = beanPath.replace('[', '.').replace("]", "");
        return "#/" + String.join("/", p.split("\\."));
    }

    static String toPointer(List<JsonMappingException.Reference> path) {
        return "#/" + path.stream()
                .map(r -> r.getFieldName() != null ? r.getFieldName() : String.valueOf(r.getIndex()))
                .collect(Collectors.joining("/"));
    }

    private static String describe(MismatchedInputException mie) {
        Class<?> t = mie.getTargetType();
        if (t == null) return "kiểu khác";
        if (t.isEnum()) return "một trong " + Arrays.toString(t.getEnumConstants());
        if (t == int.class || t == Integer.class || t == long.class || t == Long.class) return "số nguyên";
        if (t == String.class) return "chuỗi";
        return t.getSimpleName();                                     // không lộ tên package
    }
}
