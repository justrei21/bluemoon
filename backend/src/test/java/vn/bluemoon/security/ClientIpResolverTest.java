package vn.bluemoon.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import vn.bluemoon.config.AppProperties;

class ClientIpResolverTest {

    @Test
    void resolve_ignoresForwardedForWhenTrustProxyDisabled() {
        AppProperties properties = new AppProperties();
        properties.getRateLimit().setTrustProxyHeaders(false);
        properties.getRateLimit().setTrustedProxyCidrs(List.of("10.0.0.0/8"));
        ClientIpResolver resolver = new ClientIpResolver(properties);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.1.2.3");
        request.addHeader("X-Forwarded-For", "203.0.113.50, 10.1.2.3");

        assertThat(resolver.resolve(request)).isEqualTo("10.1.2.3");
    }

    @Test
    void resolve_ignoresForwardedForWhenRemoteAddrOutsideTrustedCidrOrCidrEmpty() {
        AppProperties emptyCidrs = new AppProperties();
        emptyCidrs.getRateLimit().setTrustProxyHeaders(true);
        emptyCidrs.getRateLimit().setTrustedProxyCidrs(List.of());
        ClientIpResolver resolverNoCidrs = new ClientIpResolver(emptyCidrs);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.1.2.3");
        request.addHeader("X-Forwarded-For", "203.0.113.50");
        assertThat(resolverNoCidrs.resolve(request)).isEqualTo("10.1.2.3");

        AppProperties cidrProps = new AppProperties();
        cidrProps.getRateLimit().setTrustProxyHeaders(true);
        cidrProps.getRateLimit().setTrustedProxyCidrs(List.of("10.0.0.0/8"));
        ClientIpResolver resolverWithCidr = new ClientIpResolver(cidrProps);

        MockHttpServletRequest untrustedReq = new MockHttpServletRequest();
        untrustedReq.setRemoteAddr("192.0.2.99");
        untrustedReq.addHeader("X-Forwarded-For", "203.0.113.50");
        assertThat(resolverWithCidr.resolve(untrustedReq)).isEqualTo("192.0.2.99");
    }

    @Test
    void resolve_usesFirstForwardedIpWhenProxyTrusted_andFallsBackWhenHeaderBlank() {
        AppProperties properties = new AppProperties();
        properties.getRateLimit().setTrustProxyHeaders(true);
        properties.getRateLimit().setTrustedProxyCidrs(List.of("10.0.0.0/8", "127.0.0.1/32"));
        ClientIpResolver resolver = new ClientIpResolver(properties);

        MockHttpServletRequest trustedReq = new MockHttpServletRequest();
        trustedReq.setRemoteAddr("10.10.0.5");
        trustedReq.addHeader("X-Forwarded-For", " 203.0.113.77 , 10.10.0.5");
        assertThat(resolver.resolve(trustedReq)).isEqualTo("203.0.113.77");

        MockHttpServletRequest emptyFirstReq = new MockHttpServletRequest();
        emptyFirstReq.setRemoteAddr("127.0.0.1");
        emptyFirstReq.addHeader("X-Forwarded-For", " , 203.0.113.77");
        assertThat(resolver.resolve(emptyFirstReq)).isEqualTo("127.0.0.1");

        MockHttpServletRequest noHeaderReq = new MockHttpServletRequest();
        noHeaderReq.setRemoteAddr("127.0.0.1");
        assertThat(resolver.resolve(noHeaderReq)).isEqualTo("127.0.0.1");
    }
}
