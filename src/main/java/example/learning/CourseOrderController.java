package example.learning;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CourseOrderController {
    private final CourseOrderService service;
    public CourseOrderController(CourseOrderService service) { this.service = service; }

    @PostMapping("/courses/orders/notify")
    public Map<String, String> notifyStudent(@RequestBody CourseOrderService.OrderUpdate update) {
        return Map.of("message_id", service.send(update));
    }

    @PostMapping("/courses/sending-domain")
    public Map<String, String> sendingDomain(@RequestBody CourseOrderService.DomainSetup setup) {
        return Map.of("verification_status", service.onboard(setup).path("status").asText());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(InfraiClient.InfraiError.class)
    public ResponseEntity<Map<String, String>> rejected(InfraiClient.InfraiError e) {
        HttpStatus status = e.status >= 400 && e.status < 500 ? HttpStatus.valueOf(e.status) : HttpStatus.BAD_GATEWAY;
        return ResponseEntity.status(status).body(Map.of("error", e.code, "detail", e.getMessage()));
    }
}
