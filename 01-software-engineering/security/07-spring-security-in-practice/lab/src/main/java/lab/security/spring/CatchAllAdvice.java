package lab.security.spring;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** SAI có chủ đích: nuốt luôn AccessDeniedException ném từ service. Chỉ bật bằng lab.catch-all=true. */
@RestControllerAdvice
@ConditionalOnProperty("lab.catch-all")
class CatchAllAdvice {
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    String any(Exception e) { return "internal error"; }
}
