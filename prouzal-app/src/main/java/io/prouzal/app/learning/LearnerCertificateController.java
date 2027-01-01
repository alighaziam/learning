package io.prouzal.app.learning;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.kernel.audit.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
public class LearnerCertificateController {
    private final JdbcTemplate jdbc;
    private final CourseCatalogService catalog;
    private final AuditService audit;
    private final LearnerCertificateReadAuditRecorder readAudit;
    private static final Logger log = LoggerFactory.getLogger(LearnerCertificateController.class);

    public LearnerCertificateController(JdbcTemplate jdbc, CourseCatalogService catalog) {
        this(jdbc, catalog, null, null);
    }

    @Autowired
    public LearnerCertificateController(JdbcTemplate jdbc, CourseCatalogService catalog, AuditService audit,
                                        LearnerCertificateReadAuditRecorder readAudit) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.audit = audit;
        this.readAudit = readAudit;
    }

    @GetMapping("/api/v1/me/certificates")
    @PreAuthorize("hasRole('LEARNER')")
    public List<CertificateResponse> mine(JwtAuthenticationToken authentication) {
        String subject = subject(authentication);
        List<CertificateResponse> certificates = jdbc.query("""
                SELECT ID, ENROLLMENT_ID, COURSE_ID, COURSE_TITLE, SERIAL_NO, ISSUED_AT
                FROM LEARNING_CERTIFICATES
                WHERE LEARNER_SUBJECT=?
                ORDER BY ISSUED_AT DESC, ID ASC
                """, (rs, row) -> new CertificateResponse(
                rs.getString("ID"), rs.getString("ENROLLMENT_ID"), rs.getString("COURSE_ID"),
                rs.getString("COURSE_TITLE"), rs.getString("SERIAL_NO"),
                rs.getTimestamp("ISSUED_AT").toInstant()), subject);
        if (readAudit != null) {
            try {
                readAudit.record(subject, certificates.size());
            } catch (RuntimeException exception) {
                log.error("Unable to persist learner certificate read audit event", exception);
            }
        }
        return certificates;
    }

    @PostMapping("/api/v1/me/certificates/enrollments/{enrollmentId}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('LEARNER')")
    @Transactional
    public CertificateResponse issue(@PathVariable String enrollmentId,
                                     JwtAuthenticationToken authentication) {
        String subject = subject(authentication);
        var existing = findByEnrollmentAndSubject(enrollmentId, subject);
        if (existing != null) {
            return existing;
        }

        EnrollmentSnapshot enrollment;
        try {
            enrollment = jdbc.queryForObject("""
                    SELECT ID, COURSE_ID, STATUS
                    FROM LEARNING_ENROLLMENTS
                    WHERE ID=? AND LEARNER_SUBJECT=?
                    """, (rs, row) -> new EnrollmentSnapshot(
                    rs.getString("ID"), rs.getString("COURSE_ID"), rs.getString("STATUS")),
                    enrollmentId, subject);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Completed enrollment not found");
        }
        if (!"COMPLETED".equals(enrollment.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A certificate is available only after course completion");
        }

        String courseTitle = catalog.get(enrollment.courseId()).title();
        Instant issuedAt = Instant.now();
        CertificateResponse certificate = new CertificateResponse(
                UUID.randomUUID().toString(), enrollment.id(), enrollment.courseId(),
                courseTitle, UUID.randomUUID().toString(), issuedAt);
        try {
            jdbc.update("""
                    INSERT INTO LEARNING_CERTIFICATES
                    (ID, ENROLLMENT_ID, LEARNER_SUBJECT, COURSE_ID, COURSE_TITLE, SERIAL_NO, ISSUED_AT)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, certificate.id(), certificate.enrollmentId(), subject, certificate.courseId(),
                    certificate.courseTitle(), certificate.serialNumber(), Timestamp.from(issuedAt));
            if (audit != null) {
                audit.record(subject, "LEARNER_CERTIFICATE_ISSUED", "LEARNER_CERTIFICATE",
                        certificate.id(), "SUCCESS", null, "enrollmentId=" + enrollment.id()
                                + ";courseId=" + enrollment.courseId());
            }
            return certificate;
        } catch (DuplicateKeyException ex) {
            CertificateResponse concurrent = findByEnrollmentAndSubject(enrollmentId, subject);
            if (concurrent != null) {
                return concurrent;
            }
            throw ex;
        }
    }

    @GetMapping("/api/v1/certificates/verify/{serialNumber}")
    public CertificateVerification verify(@PathVariable String serialNumber) {
        if (serialNumber == null || serialNumber.length() > 36) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Certificate not found");
        }
        try {
            return jdbc.queryForObject("""
                    SELECT SERIAL_NO, COURSE_TITLE, ISSUED_AT
                    FROM LEARNING_CERTIFICATES
                    WHERE SERIAL_NO=?
                    """, (rs, row) -> new CertificateVerification(
                    rs.getString("SERIAL_NO"), rs.getString("COURSE_TITLE"),
                    rs.getTimestamp("ISSUED_AT").toInstant(), true), serialNumber);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Certificate not found");
        }
    }

    private CertificateResponse findByEnrollmentAndSubject(String enrollmentId, String subject) {
        List<CertificateResponse> results = jdbc.query("""
                SELECT ID, ENROLLMENT_ID, COURSE_ID, COURSE_TITLE, SERIAL_NO, ISSUED_AT
                FROM LEARNING_CERTIFICATES
                WHERE ENROLLMENT_ID=? AND LEARNER_SUBJECT=?
                """, (rs, row) -> new CertificateResponse(
                rs.getString("ID"), rs.getString("ENROLLMENT_ID"), rs.getString("COURSE_ID"),
                rs.getString("COURSE_TITLE"), rs.getString("SERIAL_NO"),
                rs.getTimestamp("ISSUED_AT").toInstant()), enrollmentId, subject);
        return results.stream().findFirst().orElse(null);
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return value;
    }

    record EnrollmentSnapshot(String id, String courseId, String status) {}
    public record CertificateResponse(String id, String enrollmentId, String courseId,
                                      String courseTitle, String serialNumber, Instant issuedAt) {}
    public record CertificateVerification(String serialNumber, String courseTitle,
                                          Instant issuedAt, boolean valid) {}
}
