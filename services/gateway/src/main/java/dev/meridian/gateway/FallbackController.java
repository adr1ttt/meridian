package dev.meridian.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class FallbackController {

    @RequestMapping("/unavailable")
    ProblemDetail unavailable() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, "This part of the store is not responding. Try again shortly.");
        problem.setProperty("code", "service_unavailable");
        return problem;
    }
}
