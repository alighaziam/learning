package io.prouzal.billing.api;

import io.prouzal.billing.application.InvoiceService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class BillingControllerTest {

    private final InvoiceService service = mock(InvoiceService.class);
    private final BillingController controller = new BillingController(service);
    private final JwtAuthenticationToken authentication = new JwtAuthenticationToken(
            Jwt.withTokenValue("test-token")
                    .header("alg", "none")
                    .subject("learner-42")
                    .build());

    @Test
    void listsOnlyTheAuthenticatedLearnerInvoicesAndPassesAllFilters() {
        Page<io.prouzal.billing.api.dto.InvoiceResponse> expected = Page.empty();
        when(service.mine("learner-42", "course fee", InvoiceStatus.PAID,
                2, 15, "issuedAt", "ASC")).thenReturn(expected);

        var result = controller.mine("course fee", InvoiceStatus.PAID,
                2, 15, "issuedAt", "ASC", authentication);

        assertThat(result).isSameAs(expected);
        verify(service).mine("learner-42", "course fee", InvoiceStatus.PAID,
                2, 15, "issuedAt", "ASC");
        verifyNoMoreInteractions(service);
    }

    @Test
    void retrievesInvoiceUsingAuthenticatedLearnerSubject() {
        controller.get("invoice-123", authentication);

        verify(service).getMine("invoice-123", "learner-42");
        verifyNoMoreInteractions(service);
    }
}
