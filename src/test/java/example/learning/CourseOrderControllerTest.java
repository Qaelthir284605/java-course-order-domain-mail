package example.learning;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CourseOrderControllerTest {
    @Test void returnsTopLevelVerificationStatus() throws Exception {
        var response = new ObjectMapper().readTree("{\"status\":\"pending_dns\"}");
        var service = new CourseOrderService(null) {
            @Override public com.fasterxml.jackson.databind.JsonNode onboard(DomainSetup setup) {
                return response;
            }
        };
        var setup = new CourseOrderService.DomainSetup("courses.example.org", "spf", "dkim", "key", "dmarc");

        assertEquals("pending_dns", new CourseOrderController(service).sendingDomain(setup).get("verification_status"));
    }
}
