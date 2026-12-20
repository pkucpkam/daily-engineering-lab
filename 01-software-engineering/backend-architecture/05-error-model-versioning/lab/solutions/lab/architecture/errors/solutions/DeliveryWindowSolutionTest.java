package lab.architecture.errors.solutions;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lab.architecture.errors.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lời giải E6 — validation liên trường (cross-field) bằng constraint cấp class.
 * Quy tắc: deliveryWindow.to > from, cửa sổ ≤ 4 giờ, from ≥ bây giờ + 2 giờ.
 * Dùng MockMvc standalone + GlobalExceptionHandler của lab → lỗi ra đúng định dạng chung.
 * Prefix /solution-e6 vì package này cũng được @SpringBootApplication quét khi chạy các test khác.
 */
class DeliveryWindowSolutionTest {

    // Đồng hồ cố định → test không phụ thuộc giờ chạy
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-20T08:00:00Z"), ZoneOffset.UTC);

    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @Constraint(validatedBy = DeliveryWindowValidator.class)
    @interface ValidDeliveryWindow {
        String message() default "cửa sổ giao hàng không hợp lệ";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    public static class DeliveryWindowValidator implements ConstraintValidator<ValidDeliveryWindow, DeliveryWindow> {
        @Override
        public boolean isValid(DeliveryWindow w, ConstraintValidatorContext ctx) {
            if (w == null || w.from() == null || w.to() == null) return true;   // @NotNull lo phần thiếu — mỗi constraint một việc
            String problem = null;
            if (!w.to().isAfter(w.from())) problem = "to phải sau from";
            else if (Duration.between(w.from(), w.to()).compareTo(Duration.ofHours(4)) > 0) problem = "cửa sổ tối đa 4 giờ";
            else if (w.from().isBefore(Instant.now(CLOCK).plus(Duration.ofHours(2)))) problem = "from phải sau thời điểm hiện tại ít nhất 2 giờ";
            if (problem == null) return true;
            // Thay message mặc định bằng message cụ thể cho từng nhánh
            ctx.disableDefaultConstraintViolation();
            ctx.buildConstraintViolationWithTemplate(problem).addConstraintViolation();
            return false;
        }
    }

    @ValidDeliveryWindow
    record DeliveryWindow(@NotNull(message = "from bắt buộc") Instant from, @NotNull(message = "to bắt buộc") Instant to) {
    }

    record ScheduleRequest(@NotNull(message = "deliveryWindow bắt buộc") @Valid DeliveryWindow deliveryWindow) {
    }

    @RestController
    static class ScheduleController {
        @PostMapping("/solution-e6/schedules")
        ResponseEntity<ScheduleRequest> schedule(@Valid @RequestBody ScheduleRequest req) {
            return ResponseEntity.ok(req);
        }
    }

    final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ScheduleController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private org.springframework.test.web.servlet.ResultActions send(String from, String to) throws Exception {
        return mvc.perform(post("/solution-e6/schedules").contentType(MediaType.APPLICATION_JSON)
                .content("{\"deliveryWindow\":{\"from\":\"" + from + "\",\"to\":\"" + to + "\"}}"));
    }

    @Test
    void validWindow_passes() throws Exception {
        send("2026-12-20T13:00:00Z", "2026-12-20T15:00:00Z").andExpect(status().isOk());
    }

    @Test
    void toBeforeFrom_isReportedOnTheObject_withItsOwnCode() throws Exception {
        // Constraint cấp class trên object LỒNG → FieldError trên "deliveryWindow" → pointer #/deliveryWindow
        send("2026-12-20T15:00:00Z", "2026-12-20T13:00:00Z")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].pointer").value("#/deliveryWindow"))
                .andExpect(jsonPath("$.errors[0].code").value("ValidDeliveryWindow"))
                .andExpect(jsonPath("$.errors[0].detail").value("to phải sau from"));
    }

    @Test
    void windowTooLong_andTooSoon_haveSpecificMessages() throws Exception {
        send("2026-12-20T13:00:00Z", "2026-12-20T19:00:00Z")
                .andExpect(jsonPath("$.errors[0].detail").value("cửa sổ tối đa 4 giờ"));
        send("2026-12-20T09:00:00Z", "2026-12-20T10:00:00Z")
                .andExpect(jsonPath("$.errors[0].detail").value("from phải sau thời điểm hiện tại ít nhất 2 giờ"));
    }

    @Test
    void missingField_isReportedByNotNull_notByTheCrossFieldValidator() throws Exception {
        mvc.perform(post("/solution-e6/schedules").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deliveryWindow\":{\"from\":\"2026-12-20T13:00:00Z\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].pointer").value("#/deliveryWindow/to"))
                .andExpect(jsonPath("$.errors[0].code").value("NotNull"));
    }
}
