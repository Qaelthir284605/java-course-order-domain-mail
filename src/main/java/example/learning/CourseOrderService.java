package example.learning;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class CourseOrderService {
    private final InfraiClient infrai;

    public CourseOrderService(InfraiClient infrai) { this.infrai = infrai; }

    public record OrderUpdate(String orderId, String studentEmail, String courseTitle,
                              String phase, String accessUrl) {}
    public record Notice(String subject, String text) {}

    public static Notice decide(OrderUpdate order) {
        if (order.orderId() == null || order.orderId().isBlank() || order.studentEmail() == null ||
            order.studentEmail().isBlank() || order.courseTitle() == null || order.courseTitle().isBlank())
            throw new IllegalArgumentException("orderId, studentEmail and courseTitle are required");
        return switch (order.phase()) {
            case "CHECKOUT" -> new Notice("Order " + order.orderId() + " received",
                "We received your order for " + order.courseTitle() + ". Your course access is being prepared.");
            case "FULFILLED" -> {
                if (order.accessUrl() == null || !order.accessUrl().startsWith("https://"))
                    throw new IllegalArgumentException("FULFILLED requires an HTTPS accessUrl");
                yield new Notice("Your course is ready: " + order.courseTitle(),
                    "Your order " + order.orderId() + " is ready. Open your course: " + order.accessUrl());
            }
            case "RECEIPT" -> new Notice("Receipt for order " + order.orderId(),
                "This is your receipt for " + order.courseTitle() + " (order " + order.orderId() + ").");
            default -> throw new IllegalArgumentException("phase must be CHECKOUT, FULFILLED or RECEIPT");
        };
    }

    public String send(OrderUpdate order) {
        Notice notice = decide(order);
        JsonNode data = infrai.call("POST", "/v1/email/send",
            Map.of("to", order.studentEmail(), "subject", notice.subject(), "body", notice.text()),
            "course-order:" + order.orderId() + ":" + order.phase());
        return data.path("message_id").asText();
    }

    public JsonNode onboard(DomainSetup setup) {
        if (setup.domain() == null || setup.domain().isBlank() || setup.spf() == null ||
            setup.dkimName() == null || setup.dkimContent() == null || setup.dmarc() == null)
            throw new IllegalArgumentException("domain and all DNS values are required");
        JsonNode domain = infrai.call("POST", "/v1/dns/domain/add", Map.of("domain", setup.domain()),
            "course-domain:" + setup.domain());
        String zoneId = domain.path("zone_id").asText();
        if (zoneId.isBlank()) throw new IllegalStateException("Domain response has no zone_id");
        record(zoneId, "TXT", setup.domain(), setup.spf());
        record(zoneId, "TXT", setup.dkimName(), setup.dkimContent());
        record(zoneId, "TXT", "_dmarc." + setup.domain(), setup.dmarc());
        return infrai.call("POST", "/v1/email/domain/verify", Map.of("domain", setup.domain()),
            "course-domain-verify:" + setup.domain());
    }

    private void record(String zoneId, String type, String name, String content) {
        infrai.call("PUT", "/v1/dns/record/upsert",
            Map.of("zone_id", zoneId, "record_type", type, "name", name, "content", content),
            "course-dns:" + zoneId + ":" + name);
    }

    public record DomainSetup(String domain, String spf, String dkimName, String dkimContent, String dmarc) {}
}
