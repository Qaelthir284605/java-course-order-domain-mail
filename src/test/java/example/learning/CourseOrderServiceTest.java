package example.learning;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CourseOrderServiceTest {
    @Test void fulfillmentNeedsARealCourseLink() {
        var ready = new CourseOrderService.OrderUpdate("EDU-42", "learner@example.org",
            "Algebra Foundations", "FULFILLED", "https://courses.example.org/algebra");
        assertTrue(CourseOrderService.decide(ready).text().contains("https://courses.example.org/algebra"));
        var pending = new CourseOrderService.OrderUpdate("EDU-42", "learner@example.org",
            "Algebra Foundations", "FULFILLED", null);
        assertThrows(IllegalArgumentException.class, () -> CourseOrderService.decide(pending));
    }
}
