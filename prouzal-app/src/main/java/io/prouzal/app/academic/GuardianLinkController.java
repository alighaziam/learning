package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class GuardianLinkController {
    private final JdbcTemplate jdbc;
    private final AuditService auditService;
    private final GuardianLinkReadAuditRecorder readAuditRecorder;
    private static final Logger log = LoggerFactory.getLogger(GuardianLinkController.class);

    @org.springframework.beans.factory.annotation.Autowired
    public GuardianLinkController(JdbcTemplate jdbc, AuditService auditService,
                                  GuardianLinkReadAuditRecorder readAuditRecorder) {
        this.jdbc = jdbc;
        this.auditService = auditService;
        this.readAuditRecorder = readAuditRecorder;
    }

    GuardianLinkController(JdbcTemplate jdbc, AuditService auditService) { this(jdbc, auditService, null); }
    GuardianLinkController(JdbcTemplate jdbc) { this(jdbc, null, null); }

    @PostMapping("/admin/guardian-links")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public GuardianLink create(@Valid @RequestBody CreateGuardianLink request, JwtAuthenticationToken authentication) {
        String admin = subject(authentication);
        String guardian = request.guardianSubject().trim();
        String learner = request.learnerSubject().trim();
        if (guardian.equals(learner)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Guardian and learner must be different accounts");
        String id = UUID.randomUUID().toString();
        try {
            jdbc.update("""
                    INSERT INTO SCHOOL_GUARDIAN_LINKS
                        (ID,GUARDIAN_SUBJECT,LEARNER_SUBJECT,STATUS,CREATED_BY,CREATED_AT)
                    VALUES (?,?,?,'PENDING_GUARDIAN',?,SYSTIMESTAMP)
                    """, id, guardian, learner, admin);
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An open guardian link already exists for these accounts");
        }
        audit(id, "CREATED", admin);
        return find(id);
    }

    @GetMapping("/admin/guardian-links")
    @PreAuthorize("hasRole('ADMIN')")
    public List<GuardianLink> adminList(@RequestParam(required = false) String status,
                                        JwtAuthenticationToken authentication) {
        if (status != null && !List.of("PENDING_GUARDIAN", "PENDING_LEARNER", "ACTIVE", "REVOKED").contains(status))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid guardian link status");
        String sql = """
                SELECT ID,GUARDIAN_SUBJECT,LEARNER_SUBJECT,STATUS,CREATED_AT,
                       GUARDIAN_CONSENT_AT,LEARNER_CONSENT_AT,REVOKED_AT
                  FROM SCHOOL_GUARDIAN_LINKS
                """ + (status == null ? "" : " WHERE STATUS=? ")
                + " ORDER BY CREATED_AT DESC FETCH FIRST 500 ROWS ONLY";
        List<GuardianLink> result = status == null ? jdbc.query(sql, linkMapper()) : jdbc.query(sql, linkMapper(), status);
        recordRead(subject(authentication), "GUARDIAN_LINK_ADMIN_LIST_VIEWED", "admin-list", result.size());
        return result;
    }

    @GetMapping("/guardian/links/pending")
    @PreAuthorize("isAuthenticated()")
    public List<GuardianLink> pendingForGuardian(JwtAuthenticationToken authentication) {
        String guardian = subject(authentication);
        List<GuardianLink> result = jdbc.query("""
                SELECT ID,GUARDIAN_SUBJECT,LEARNER_SUBJECT,STATUS,CREATED_AT,
                       GUARDIAN_CONSENT_AT,LEARNER_CONSENT_AT,REVOKED_AT
                  FROM SCHOOL_GUARDIAN_LINKS
                 WHERE GUARDIAN_SUBJECT=? AND STATUS IN ('PENDING_GUARDIAN','PENDING_LEARNER')
                 ORDER BY CREATED_AT DESC FETCH FIRST 100 ROWS ONLY
                """, linkMapper(), guardian);
        recordRead(guardian, "GUARDIAN_PENDING_LINKS_VIEWED", "guardian-pending-list", result.size());
        return result;
    }

    @PostMapping("/guardian/links/{linkId}/accept")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public GuardianLink guardianAccept(@PathVariable String linkId, JwtAuthenticationToken authentication) {
        String actor = subject(authentication);
        LinkRow link = lock(linkId);
        if (!link.guardianSubject().equals(actor)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if ("REVOKED".equals(link.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Guardian link is revoked");
        if (link.guardianConsentAt() == null) {
            jdbc.update("UPDATE SCHOOL_GUARDIAN_LINKS SET GUARDIAN_CONSENT_AT=SYSTIMESTAMP, STATUS=? WHERE ID=?",
                    link.learnerConsentAt() == null ? "PENDING_LEARNER" : "ACTIVE", linkId);
            audit(linkId, "GUARDIAN_ACCEPTED", actor);
        }
        return find(linkId);
    }

    @PostMapping("/me/guardian-links/{linkId}/consent")
    @PreAuthorize("hasRole('LEARNER')")
    @Transactional
    public GuardianLink learnerConsent(@PathVariable String linkId, JwtAuthenticationToken authentication) {
        String actor = subject(authentication);
        LinkRow link = lock(linkId);
        if (!link.learnerSubject().equals(actor)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if ("REVOKED".equals(link.status())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Guardian link is revoked");
        if (link.learnerConsentAt() == null) {
            jdbc.update("UPDATE SCHOOL_GUARDIAN_LINKS SET LEARNER_CONSENT_AT=SYSTIMESTAMP, STATUS=? WHERE ID=?",
                    link.guardianConsentAt() == null ? "PENDING_GUARDIAN" : "ACTIVE", linkId);
            audit(linkId, "LEARNER_CONSENTED", actor);
        }
        return find(linkId);
    }

    @GetMapping("/me/guardian-links")
    @PreAuthorize("hasRole('LEARNER')")
    public List<GuardianLink> learnerLinks(JwtAuthenticationToken authentication) {
        String learner = subject(authentication);
        List<GuardianLink> result = jdbc.query("""
                SELECT ID,GUARDIAN_SUBJECT,LEARNER_SUBJECT,STATUS,CREATED_AT,
                       GUARDIAN_CONSENT_AT,LEARNER_CONSENT_AT,REVOKED_AT
                  FROM SCHOOL_GUARDIAN_LINKS
                 WHERE LEARNER_SUBJECT=?
                 ORDER BY CREATED_AT DESC FETCH FIRST 100 ROWS ONLY
                """, linkMapper(), learner);
        recordRead(learner, "LEARNER_GUARDIAN_LINKS_VIEWED", "learner-link-list", result.size());
        return result;
    }

    @GetMapping("/guardian/children")
    @PreAuthorize("isAuthenticated()")
    public List<GuardianChild> activeChildren(JwtAuthenticationToken authentication) {
        String guardian = subject(authentication);
        List<GuardianChild> result = jdbc.query("""
                SELECT ID,LEARNER_SUBJECT,CREATED_AT,GUARDIAN_CONSENT_AT,LEARNER_CONSENT_AT
                  FROM SCHOOL_GUARDIAN_LINKS
                 WHERE GUARDIAN_SUBJECT=? AND STATUS='ACTIVE'
                 ORDER BY CREATED_AT DESC FETCH FIRST 100 ROWS ONLY
                """, (rs, row) -> new GuardianChild(rs.getString("ID"), rs.getString("LEARNER_SUBJECT"),
                rs.getTimestamp("CREATED_AT").toInstant(), rs.getTimestamp("GUARDIAN_CONSENT_AT").toInstant(),
                rs.getTimestamp("LEARNER_CONSENT_AT").toInstant()), guardian);
        recordRead(guardian, "GUARDIAN_ACTIVE_CHILDREN_VIEWED", "guardian-active-children", result.size());
        return result;
    }

    @DeleteMapping("/guardian/links/{linkId}")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void revokeByParty(@PathVariable String linkId, JwtAuthenticationToken authentication) {
        String actor = subject(authentication);
        LinkRow link = lock(linkId);
        if (!link.guardianSubject().equals(actor) && !link.learnerSubject().equals(actor))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        revoke(link, actor);
    }

    @DeleteMapping("/admin/guardian-links/{linkId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void revokeByAdmin(@PathVariable String linkId, JwtAuthenticationToken authentication) {
        revoke(lock(linkId), subject(authentication));
    }

    private void revoke(LinkRow link, String actor) {
        if ("REVOKED".equals(link.status())) return;
        jdbc.update("""
                UPDATE SCHOOL_GUARDIAN_LINKS
                   SET STATUS='REVOKED', REVOKED_AT=SYSTIMESTAMP, REVOKED_BY=?
                 WHERE ID=?
                """, actor, link.id());
        audit(link.id(), "REVOKED", actor);
    }

    private LinkRow lock(String id) {
        validateId(id);
        try {
            return jdbc.queryForObject("""
                    SELECT ID,GUARDIAN_SUBJECT,LEARNER_SUBJECT,STATUS,CREATED_AT,
                           GUARDIAN_CONSENT_AT,LEARNER_CONSENT_AT
                      FROM SCHOOL_GUARDIAN_LINKS WHERE ID=? FOR UPDATE
                    """, (rs, row) -> new LinkRow(rs.getString("ID"), rs.getString("GUARDIAN_SUBJECT"),
                    rs.getString("LEARNER_SUBJECT"), rs.getString("STATUS"), rs.getTimestamp("CREATED_AT").toInstant(),
                    instant(rs.getTimestamp("GUARDIAN_CONSENT_AT")), instant(rs.getTimestamp("LEARNER_CONSENT_AT"))), id);
        } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private GuardianLink find(String id) {
        return jdbc.queryForObject("""
                SELECT ID,GUARDIAN_SUBJECT,LEARNER_SUBJECT,STATUS,CREATED_AT,
                       GUARDIAN_CONSENT_AT,LEARNER_CONSENT_AT,REVOKED_AT
                  FROM SCHOOL_GUARDIAN_LINKS WHERE ID=?
                """, linkMapper(), id);
    }

    private org.springframework.jdbc.core.RowMapper<GuardianLink> linkMapper() {
        return (rs, row) -> new GuardianLink(rs.getString("ID"), rs.getString("GUARDIAN_SUBJECT"),
                rs.getString("LEARNER_SUBJECT"), rs.getString("STATUS"), rs.getTimestamp("CREATED_AT").toInstant(),
                instant(rs.getTimestamp("GUARDIAN_CONSENT_AT")), instant(rs.getTimestamp("LEARNER_CONSENT_AT")),
                instant(rs.getTimestamp("REVOKED_AT")));
    }

    private java.time.Instant instant(java.sql.Timestamp value) { return value == null ? null : value.toInstant(); }

    private void recordRead(String actor, String action, String scope, int itemCount) {
        if (readAuditRecorder == null) return;
        try {
            readAuditRecorder.recordRead(actor, action, scope, itemCount);
        } catch (RuntimeException exception) {
            // Audit storage failure must not make an authorized relationship read unavailable.
            log.error("Unable to persist guardian-link read audit event", exception);
        }
    }

    private void audit(String id, String action, String actor) {
        if (auditService != null) {
            auditService.record(actor, "GUARDIAN_LINK_" + action, "GUARDIAN_LINK", id,
                    "SUCCESS", null, "transition=" + action);
        }
        jdbc.update("""
                INSERT INTO SCHOOL_GUARDIAN_LINK_AUDIT (ID,LINK_ID,ACTION,ACTOR_SUBJECT,OCCURRED_AT)
                VALUES (?,?,?,?,SYSTIMESTAMP)
                """, UUID.randomUUID().toString(), id, action, actor);
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }

    private void validateId(String value) {
        try { UUID.fromString(value); } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private record LinkRow(String id, String guardianSubject, String learnerSubject, String status,
                           java.time.Instant createdAt, java.time.Instant guardianConsentAt,
                           java.time.Instant learnerConsentAt) {}
    public record CreateGuardianLink(@NotBlank @Size(max = 255) String guardianSubject,
                                     @NotBlank @Size(max = 255) String learnerSubject) {}
    public record GuardianLink(String id, String guardianSubject, String learnerSubject, String status,
                               java.time.Instant createdAt, java.time.Instant guardianConsentAt,
                               java.time.Instant learnerConsentAt, java.time.Instant revokedAt) {}
    public record GuardianChild(String linkId, String learnerSubject, java.time.Instant linkedAt,
                                java.time.Instant guardianConsentAt, java.time.Instant learnerConsentAt) {}
}