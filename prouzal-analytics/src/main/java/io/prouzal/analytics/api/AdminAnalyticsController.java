package io.prouzal.analytics.api;
import io.prouzal.analytics.application.AnalyticsQueryService;
import io.prouzal.analytics.application.AnalyticsSummary;
import io.prouzal.analytics.application.EducationalAnalyticsSummary;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
@RestController @Validated @RequestMapping("/api/v1/admin/analytics") @PreAuthorize("hasRole('ADMIN')")
public class AdminAnalyticsController{
 private final AnalyticsQueryService analytics;
 public AdminAnalyticsController(AnalyticsQueryService analytics){this.analytics=analytics;}
 @GetMapping("/events") public AnalyticsSummary events(@RequestParam @NotNull @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) Instant from,@RequestParam @NotNull @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) Instant to){return analytics.summary(from,to);}
 @GetMapping("/education") public EducationalAnalyticsSummary education(@RequestParam @NotNull @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) Instant from,@RequestParam @NotNull @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) Instant to){return analytics.educationalSummary(from,to);}
}