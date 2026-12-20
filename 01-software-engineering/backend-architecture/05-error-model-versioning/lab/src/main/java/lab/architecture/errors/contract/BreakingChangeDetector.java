package lab.architecture.errors.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * So sánh hai tài liệu OpenAPI 3 (bản đã phát hành vs bản đề xuất) và liệt kê thay đổi phá vỡ client.
 *
 * Quy tắc cốt lõi: một thay đổi an toàn hay không phụ thuộc HƯỚNG dữ liệu.
 *  - REQUEST (client → server): server được phép NỚI (chấp nhận nhiều hơn), không được SIẾT
 *    (thêm trường bắt buộc, giảm maxLength, bỏ giá trị enum, đổi kiểu).
 *  - RESPONSE (server → client): server được phép THÊM, không được BỚT/ĐỔI (xóa trường, đổi kiểu,
 *    trường từng luôn có nay có thể vắng). Thêm giá trị enum = WARNING: client đọc nghiêm ngặt sẽ vỡ.
 *
 * Bản đơn giản cho mục đích học (không xử lý allOf/oneOf, response lỗi). Production: oasdiff, openapi-diff.
 */
public final class BreakingChangeDetector {

    public enum Severity { BREAKING, WARNING }

    public record Finding(Severity severity, String where, String what) {
        @Override
        public String toString() {
            return "%-8s %s — %s".formatted(severity, where, what);
        }
    }

    private enum Direction { REQUEST, RESPONSE }

    private static final List<String> METHODS = List.of("get", "put", "post", "patch", "delete");
    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());   // YAML ⊃ JSON: đọc được cả hai

    private final JsonNode oldDoc;
    private final JsonNode newDoc;
    private final List<Finding> findings = new ArrayList<>();
    private final Set<String> visited = new HashSet<>();

    private BreakingChangeDetector(JsonNode oldDoc, JsonNode newDoc) {
        this.oldDoc = oldDoc;
        this.newDoc = newDoc;
    }

    public static JsonNode load(Path file) throws IOException {
        return YAML.readTree(file.toFile());
    }

    public static List<Finding> compare(JsonNode oldDoc, JsonNode newDoc) {
        BreakingChangeDetector d = new BreakingChangeDetector(oldDoc, newDoc);
        d.run();
        return List.copyOf(d.findings);
    }

    public static List<Finding> breaking(List<Finding> all) {
        return all.stream().filter(f -> f.severity() == Severity.BREAKING).toList();
    }

    private void run() {
        for (Iterator<Map.Entry<String, JsonNode>> it = oldDoc.path("paths").fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> path = it.next();
            for (String method : METHODS) {
                JsonNode oldOp = path.getValue().path(method);
                if (oldOp.isMissingNode()) continue;
                String where = method.toUpperCase() + " " + path.getKey();
                JsonNode newOp = newDoc.path("paths").path(path.getKey()).path(method);
                if (newOp.isMissingNode()) {
                    add(Severity.BREAKING, where, "operation bị xóa");
                    continue;
                }
                compareParameters(oldOp, newOp, where);
                compareSchema(jsonSchema(oldDoc, oldOp.path("requestBody")), jsonSchema(newDoc, newOp.path("requestBody")),
                        Direction.REQUEST, where + " request");
                for (Iterator<Map.Entry<String, JsonNode>> rs = oldOp.path("responses").fields(); rs.hasNext(); ) {
                    Map.Entry<String, JsonNode> r = rs.next();
                    if (!r.getKey().startsWith("2")) continue;                  // chỉ so response thành công
                    JsonNode newResp = newOp.path("responses").path(r.getKey());
                    if (newResp.isMissingNode()) {
                        add(Severity.BREAKING, where, "response " + r.getKey() + " bị xóa");
                        continue;
                    }
                    compareSchema(jsonSchema(oldDoc, r.getValue()), jsonSchema(newDoc, newResp),
                            Direction.RESPONSE, where + " " + r.getKey());
                }
            }
        }
    }

    private void compareParameters(JsonNode oldOp, JsonNode newOp, String where) {
        for (JsonNode np : newOp.path("parameters")) {
            JsonNode p = resolve(newDoc, np);
            JsonNode op = findParam(oldDoc, oldOp, p.path("name").asText(), p.path("in").asText());
            if (op == null) {
                if (p.path("required").asBoolean(false)) {
                    add(Severity.BREAKING, where, "thêm tham số bắt buộc " + p.path("in").asText() + " '" + p.path("name").asText() + "'");
                }
                continue;
            }
            if (p.path("required").asBoolean(false) && !op.path("required").asBoolean(false)) {
                add(Severity.BREAKING, where, "tham số '" + p.path("name").asText() + "' chuyển thành bắt buộc");
            }
            compareSchema(op.path("schema"), p.path("schema"), Direction.REQUEST,
                    where + " param " + p.path("name").asText());
        }
    }

    private void compareSchema(JsonNode o, JsonNode n, Direction dir, String where) {
        if (o.isMissingNode()) return;
        if (n.isMissingNode()) {
            add(Severity.BREAKING, where, "schema bị xóa");
            return;
        }
        if (!visited.add(dir + "|" + where + "|" + o.path("$ref").asText() + "|" + n.path("$ref").asText())) return;
        o = resolve(oldDoc, o);
        n = resolve(newDoc, n);

        String to = typeOf(o), tn = typeOf(n);
        if (to != null && tn != null && !to.equals(tn)) {
            add(Severity.BREAKING, where, "đổi kiểu " + to + " → " + tn);
            return;
        }
        compareEnum(o, n, dir, where);
        if (dir == Direction.REQUEST) compareConstraints(o, n, where);

        if ("array".equals(to)) {
            compareSchema(o.path("items"), n.path("items"), dir, where + "[]");
            return;
        }
        Set<String> oldReq = names(o.path("required"));
        Set<String> newReq = names(n.path("required"));
        for (Iterator<Map.Entry<String, JsonNode>> it = o.path("properties").fields(); it.hasNext(); ) {
            Map.Entry<String, JsonNode> p = it.next();
            String field = where + "." + p.getKey();
            JsonNode np = n.path("properties").path(p.getKey());
            if (np.isMissingNode()) {
                if (dir == Direction.RESPONSE) add(Severity.BREAKING, field, "trường bị xóa khỏi response");
                else add(Severity.WARNING, field, "server không còn đọc trường này (client gửi sẽ bị bỏ qua)");
                continue;
            }
            if (dir == Direction.RESPONSE && oldReq.contains(p.getKey()) && !newReq.contains(p.getKey())) {
                add(Severity.BREAKING, field, "trường từng luôn có, nay có thể vắng");
            }
            if (dir == Direction.REQUEST && newReq.contains(p.getKey()) && !oldReq.contains(p.getKey())) {
                add(Severity.BREAKING, field, "trường tùy chọn chuyển thành bắt buộc");
            }
            compareSchema(p.getValue(), np, dir, field);
        }
        if (dir == Direction.REQUEST) {
            for (String r : newReq) {
                if (o.path("properties").path(r).isMissingNode()) {
                    add(Severity.BREAKING, where + "." + r, "thêm trường bắt buộc vào request");
                }
            }
        }
    }

    private void compareEnum(JsonNode o, JsonNode n, Direction dir, String where) {
        if (!o.has("enum") || !n.has("enum")) return;
        Set<String> ov = names(o.path("enum")), nv = names(n.path("enum"));
        for (String v : ov) {
            if (!nv.contains(v)) {
                add(dir == Direction.REQUEST ? Severity.BREAKING : Severity.WARNING, where,
                        "bỏ giá trị enum " + v + (dir == Direction.REQUEST ? " (client đang gửi sẽ bị từ chối)" : ""));
            }
        }
        if (dir == Direction.RESPONSE) {
            for (String v : nv) {
                if (!ov.contains(v)) {
                    add(Severity.WARNING, where, "thêm giá trị enum " + v + " — client đọc enum nghiêm ngặt sẽ lỗi");
                }
            }
        }
    }

    /** Request: siết ràng buộc = từ chối những gì trước đây hợp lệ. */
    private void compareConstraints(JsonNode o, JsonNode n, String where) {
        for (String k : List.of("maximum", "maxLength", "maxItems")) {
            if (n.has(k) && (!o.has(k) || n.get(k).asDouble() < o.get(k).asDouble())) {
                add(Severity.BREAKING, where, "siết " + k + " " + o.path(k).asText("∞") + " → " + n.get(k).asText());
            }
        }
        for (String k : List.of("minimum", "minLength", "minItems")) {
            // JSON Schema: minLength/minItems vắng mặt = 0; minimum vắng mặt = không có cận dưới
            boolean isMinimum = k.equals("minimum");
            double oldMin = o.has(k) ? o.get(k).asDouble() : (isMinimum ? Double.NEGATIVE_INFINITY : 0);
            if (n.has(k) && n.get(k).asDouble() > oldMin) {
                add(Severity.BREAKING, where, "siết " + k + " " + o.path(k).asText(isMinimum ? "-∞" : "0")
                        + " → " + n.get(k).asText());
            }
        }
        if (n.has("pattern") && !Objects.equals(o.path("pattern").asText(null), n.get("pattern").asText())) {
            add(Severity.WARNING, where, "đổi pattern — kiểm tra giá trị cũ còn hợp lệ không");
        }
    }

    // ------------------------------------------------------------------ helpers
    private static JsonNode jsonSchema(JsonNode doc, JsonNode bodyOrResponse) {
        JsonNode content = resolve(doc, bodyOrResponse).path("content");
        if (content.has("application/json")) return content.get("application/json").path("schema");
        Iterator<JsonNode> it = content.elements();                    // springdoc mặc định ghi "*/*"
        return it.hasNext() ? it.next().path("schema") : MissingNode.getInstance();
    }

    private static JsonNode findParam(JsonNode doc, JsonNode op, String name, String in) {
        for (JsonNode p : op.path("parameters")) {
            JsonNode r = resolve(doc, p);
            if (r.path("name").asText().equals(name) && r.path("in").asText().equals(in)) return r;
        }
        return null;
    }

    private static JsonNode resolve(JsonNode doc, JsonNode node) {
        int guard = 0;
        while (node.has("$ref") && guard++ < 20) {
            String ref = node.get("$ref").asText();                    // "#/components/schemas/Money"
            node = doc.at(ref.substring(1));
        }
        return node;
    }

    private static String typeOf(JsonNode s) {
        if (s.has("type")) return s.get("type").asText();
        if (s.has("properties")) return "object";
        if (s.has("items")) return "array";
        return null;
    }

    private static Set<String> names(JsonNode arr) {
        Set<String> s = new HashSet<>();
        arr.forEach(v -> s.add(v.asText()));
        return s;
    }

    private void add(Severity s, String where, String what) {
        findings.add(new Finding(s, where, what));
    }
}
