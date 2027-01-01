package io.prouzal.app.web;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIdFilterTest {
    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void acceptsCanonicalClientRequestIdAndExposesItDuringRequest() throws Exception {
        String supplied = "A1234567-1234-1234-1234-123456789ABC";
        var request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.HEADER_NAME, supplied);
        var response = new MockHttpServletResponse();
        var observed = new AtomicReference<String>();

        filter.doFilter(request, response, (servletRequest, servletResponse) ->
                observed.set(MDC.get(RequestIdFilter.MDC_KEY)));

        assertThat(observed.get()).isEqualTo(supplied.toLowerCase(java.util.Locale.ROOT));
        assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).isEqualTo(observed.get());
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void replacesInvalidClientValueWithGeneratedUuid() throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.HEADER_NAME, "untrusted\nvalue");
        var response = new MockHttpServletResponse();
        var observed = new AtomicReference<String>();

        filter.doFilter(request, response, (servletRequest, servletResponse) ->
                observed.set(MDC.get(RequestIdFilter.MDC_KEY)));

        assertThat(UUID.fromString(observed.get())).isNotNull();
        assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).isEqualTo(observed.get());
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void generatesRequestIdWhenHeaderIsMissing() throws Exception {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (FilterChain) (servletRequest, servletResponse) -> { });

        assertThat(UUID.fromString(response.getHeader(RequestIdFilter.HEADER_NAME))).isNotNull();
    }
}
