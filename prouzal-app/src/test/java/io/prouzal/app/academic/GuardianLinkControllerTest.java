package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GuardianLinkControllerTest {
    private static final String LINK_ID = "00000000-0000-0000-0000-000000000001";
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final GuardianLinkController controller = new GuardianLinkController(jdbc, audit);

    @Test
    void rejectsSelfLinkBeforeWriting() {
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> controller.create(
                new GuardianLinkController.CreateGuardianLink("same", "same"), authentication("admin-1")))
                .getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsDuplicateOpenGuardianLinks() {
        when(jdbc.update(contains("INSERT INTO SCHOOL_GUARDIAN_LINKS"), any(Object[].class)))
                .thenThrow(new DuplicateKeyException("duplicate"));
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> controller.create(
                new GuardianLinkController.CreateGuardianLink("guardian-1", "learner-1"),
                authentication("admin-1"))).getStatusCode().value());
    }

    @Test
    void guardianCannotAcceptAnotherAccountsLink() throws Exception {
        stubLockedLink("guardian-1", "learner-1", "PENDING_GUARDIAN");
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> controller.guardianAccept(
                LINK_ID, authentication("intruder"))).getStatusCode().value());
        verify(jdbc, never()).update(contains("GUARDIAN_CONSENT_AT"), any(Object[].class));
    }

    @Test
    void revokedLinkCannotBeAccepted() throws Exception {
        stubLockedLink("guardian-1", "learner-1", "REVOKED");
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> controller.guardianAccept(
                LINK_ID, authentication("guardian-1"))).getStatusCode().value());
        verify(jdbc, never()).update(contains("GUARDIAN_CONSENT_AT"), any(Object[].class));
    }

    @Test
    void guardianAcceptanceRecordsConsentAndMovesLinkToLearnerApproval() throws Exception {
        stubLockedLink("guardian-1", "learner-1", "PENDING_GUARDIAN");
        when(jdbc.queryForObject(argThat(sql -> sql.contains("FROM SCHOOL_GUARDIAN_LINKS WHERE ID=?") && !sql.contains("FOR UPDATE")),
                any(RowMapper.class), eq(LINK_ID))).thenReturn(new GuardianLinkController.GuardianLink(
                LINK_ID, "guardian-1", "learner-1", "PENDING_LEARNER", Instant.now(), Instant.now(), null, null));

        var result = controller.guardianAccept(LINK_ID, authentication("guardian-1"));

        assertEquals("PENDING_LEARNER", result.status());
        verify(jdbc).update(contains("GUARDIAN_CONSENT_AT"), eq("PENDING_LEARNER"), eq(LINK_ID));
        verify(jdbc).update(contains("SCHOOL_GUARDIAN_LINK_AUDIT"), any(Object[].class));
        verify(audit).record("guardian-1", "GUARDIAN_LINK_GUARDIAN_ACCEPTED", "GUARDIAN_LINK",
                LINK_ID, "SUCCESS", null, "transition=GUARDIAN_ACCEPTED");
    }

    @Test
    void partyCannotRevokeAnUnrelatedLink() throws Exception {
        stubLockedLink("guardian-1", "learner-1", "ACTIVE");
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> controller.revokeByParty(
                LINK_ID, authentication("intruder"))).getStatusCode().value());
        verify(jdbc, never()).update(contains("SET STATUS='REVOKED'"), any(Object[].class));
    }

    private void stubLockedLink(String guardian, String learner, String status) throws Exception {
        when(jdbc.queryForObject(contains("FOR UPDATE"), any(RowMapper.class), eq(LINK_ID)))
                .thenAnswer(invocation -> {
                    RowMapper<?> mapper = invocation.getArgument(1);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.getString("ID")).thenReturn(LINK_ID);
                    when(rs.getString("GUARDIAN_SUBJECT")).thenReturn(guardian);
                    when(rs.getString("LEARNER_SUBJECT")).thenReturn(learner);
                    when(rs.getString("STATUS")).thenReturn(status);
                    when(rs.getTimestamp("CREATED_AT")).thenReturn(Timestamp.from(Instant.now()));
                    when(rs.getTimestamp("GUARDIAN_CONSENT_AT")).thenReturn(null);
                    when(rs.getTimestamp("LEARNER_CONSENT_AT")).thenReturn(null);
                    return mapper.mapRow(rs, 0);
                });
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}