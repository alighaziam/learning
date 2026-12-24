package io.prouzal.app.analytics;

import io.prouzal.learning.api.dto.EnrollmentStatusTrend;
import io.prouzal.learning.application.LearningService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/v1/admin/analytics")
public class AdminEnrollmentStatusTrendController {
    private static final Duration MAX_RANGE = Duration.ofDays(366);
    private final LearningService learning;

    public AdminEnrollmentStatusTrendController(LearningService learning) {
        this.learning = learning;
    }

    @GetMapping("/enrollment-status-trends")
    public List<EnrollmentStatusTrend> enrollmentStatusTrends(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        Instant now = Instant.now();
        if (from == null || to == null || !from.isBefore(to) || to.isAfter(now.plusSeconds(60))
                || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date range must be valid, not in the future, and no longer than 366 days");
        }
        return learning.enrollmentStatusTrends(from, to);
    }
}
