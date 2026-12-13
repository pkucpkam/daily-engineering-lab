package lab.architecture.restapi.solutions;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Lời giải E7 — optimistic concurrency qua HTTP: ETag (version) + If-Match → 428 / 412 / 200.
 * Dùng MockMvc standalone. Prefix /etag-demo: class nằm trong package được @SpringBootApplication quét,
 * nên khi OrdersApiTest dựng context nó cũng được đăng ký — prefix riêng tránh trùng mapping /orders/{id}.
 */
class ETagSolutionTest {

    record Note(String id, String note, long version) {
    }

    @RestController
    @RequestMapping("/etag-demo")
    static class VersionedNotesController {
        final Map<String, Note> db = new ConcurrentHashMap<>(Map.of("ord_1", new Note("ord_1", "", 1)));

        @GetMapping("/orders/{id}")
        ResponseEntity<Note> get(@PathVariable String id) {
            Note n = db.get(id);
            return ResponseEntity.ok().eTag(etag(n)).body(n);
        }

        @PatchMapping(value = "/orders/{id}", consumes = "application/merge-patch+json")
        ResponseEntity<?> patch(@PathVariable String id,
                                @RequestHeader(value = "If-Match", required = false) String ifMatch,
                                @RequestBody Map<String, String> body) {
            if (ifMatch == null) {
                return ResponseEntity.status(HttpStatus.PRECONDITION_REQUIRED)
                        .body(ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_REQUIRED, "Cần header If-Match"));
            }
            // compute() khóa theo key → kiểm tra version và ghi là một thao tác nguyên tử (DB: UPDATE ... WHERE version = ?)
            Note[] result = new Note[1];
            db.compute(id, (k, cur) -> {
                if (!etag(cur).equals(ifMatch)) return cur;
                result[0] = new Note(k, body.get("note"), cur.version() + 1);
                return result[0];
            });
            if (result[0] == null) {
                return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED)
                        .body(ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_FAILED,
                                "Đơn đã bị người khác sửa — tải lại rồi thử lại"));
            }
            return ResponseEntity.ok().eTag(etag(result[0])).body(result[0]);
        }

        static String etag(Note n) {
            return "\"" + n.version() + "\"";
        }
    }

    @Test
    void secondEditorWithAStaleETagGets412() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new VersionedNotesController()).build();

        // Cả hai nhân viên cùng mở đơn → cùng thấy ETag "1"
        String etagA = mvc.perform(get("/etag-demo/orders/ord_1")).andReturn().getResponse().getHeader("ETag");
        String etagB = mvc.perform(get("/etag-demo/orders/ord_1")).andReturn().getResponse().getHeader("ETag");

        mvc.perform(patch("/etag-demo/orders/ord_1").contentType("application/merge-patch+json").content("{\"note\":\"A: gọi trước khi giao\"}"))
                .andExpect(status().isPreconditionRequired());                          // thiếu If-Match → 428

        mvc.perform(patch("/etag-demo/orders/ord_1").header("If-Match", etagA)
                        .contentType("application/merge-patch+json").content("{\"note\":\"A: gọi trước khi giao\"}"))
                .andExpect(status().isOk()).andExpect(header().string("ETag", "\"2\""));

        mvc.perform(patch("/etag-demo/orders/ord_1").header("If-Match", etagB)
                        .contentType("application/merge-patch+json").content("{\"note\":\"B: giao buổi sáng\"}"))
                .andExpect(status().isPreconditionFailed());                             // B không ghi đè A

        mvc.perform(get("/etag-demo/orders/ord_1")).andExpect(jsonPath("$.note").value("A: gọi trước khi giao"));
    }
}
