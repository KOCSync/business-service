package com.influencer.business.api.ratelimit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitInterceptorTest {

    private static RateLimitProperties enabled(Map<String, RateLimitProperties.Rule> rules) {
        return new RateLimitProperties(true, rules,
                new RateLimitProperties.Limit(30, Duration.ofMinutes(1)));
    }

    private static MockHttpServletRequest post(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setRemoteAddr("1.2.3.4");
        return request;
    }

    @Test
    void upload_post11Lan_thu11Bi429() throws Exception {
        Map<String, RateLimitProperties.Rule> rules = new LinkedHashMap<>();
        rules.put("certificate-upload", new RateLimitProperties.Rule(
                "POST /api/v1/businesses/certificates",
                new RateLimitProperties.Limit(10, Duration.ofMinutes(2))));
        RateLimitInterceptor interceptor = new RateLimitInterceptor(enabled(rules));

        int allowed = 0;
        int rejected = 0;
        for (int i = 0; i < 11; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            if (interceptor.preHandle(post("/api/v1/businesses/certificates"), response, new Object())) {
                allowed++;
            } else {
                rejected++;
                assertThat(response.getStatus()).isEqualTo(429);
                assertThat(response.getHeader("Retry-After")).isNotBlank();
                assertThat(response.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
                assertThat(response.getContentType()).contains("problem+json");
                assertThat(response.getCharacterEncoding()).isEqualToIgnoringCase("UTF-8");
            }
        }
        assertThat(allowed).isEqualTo(10);
        assertThat(rejected).isEqualTo(1);
    }

    @Test
    void get_khongBiRateLimit() throws Exception {
        Map<String, RateLimitProperties.Rule> rules = new LinkedHashMap<>();
        rules.put("certificate-upload", new RateLimitProperties.Rule(
                "POST /api/v1/businesses/certificates",
                new RateLimitProperties.Limit(1, Duration.ofMinutes(1))));
        RateLimitInterceptor interceptor = new RateLimitInterceptor(enabled(rules));

        for (int i = 0; i < 50; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/businesses/certificates");
            request.setRemoteAddr("1.2.3.4");
            MockHttpServletResponse response = new MockHttpServletResponse();
            assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
            assertThat(response.getHeader("X-RateLimit-Limit")).isNull();
        }
    }

    @Test
    void businessCreate_post5Lan_thu6Bi429() throws Exception {
        Map<String, RateLimitProperties.Rule> rules = new LinkedHashMap<>();
        rules.put("business-create", new RateLimitProperties.Rule(
                "POST /api/v1/businesses",
                new RateLimitProperties.Limit(5, Duration.ofHours(1))));
        RateLimitInterceptor interceptor = new RateLimitInterceptor(enabled(rules));

        int allowed = 0;
        for (int i = 0; i < 6; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            if (interceptor.preHandle(post("/api/v1/businesses"), response, new Object())) {
                allowed++;
            } else {
                assertThat(response.getStatus()).isEqualTo(429);
            }
        }
        assertThat(allowed).isEqualTo(5);
    }

    @Test
    void khongMatchRule_naodungDefaultLimit() throws Exception {
        RateLimitInterceptor interceptor = new RateLimitInterceptor(
                new RateLimitProperties(true, Map.of(),
                        new RateLimitProperties.Limit(2, Duration.ofMinutes(1))));

        assertThat(interceptor.preHandle(post("/api/v1/unknown"), new MockHttpServletResponse(), new Object()))
                .isTrue();
        assertThat(interceptor.preHandle(post("/api/v1/unknown"), new MockHttpServletResponse(), new Object()))
                .isTrue();
        MockHttpServletResponse rejected = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(post("/api/v1/unknown"), rejected, new Object())).isFalse();
        assertThat(rejected.getStatus()).isEqualTo(429);
    }

    @Test
    void tatRateLimit_khongBiAnhHuong() throws Exception {
        Map<String, RateLimitProperties.Rule> rules = new LinkedHashMap<>();
        rules.put("certificate-upload", new RateLimitProperties.Rule(
                "POST /api/v1/businesses/certificates",
                new RateLimitProperties.Limit(1, Duration.ofMinutes(1))));
        RateLimitInterceptor interceptor = new RateLimitInterceptor(new RateLimitProperties(
                false, rules, new RateLimitProperties.Limit(1, Duration.ofMinutes(1))));

        for (int i = 0; i < 20; i++) {
            assertThat(interceptor.preHandle(post("/api/v1/businesses/certificates"),
                    new MockHttpServletResponse(), new Object())).isTrue();
        }
    }

    @Test
    void put_matchRuleWildcardMotSegment() throws Exception {
        Map<String, RateLimitProperties.Rule> rules = new LinkedHashMap<>();
        rules.put("business-update", new RateLimitProperties.Rule(
                "PUT /api/v1/businesses/*",
                new RateLimitProperties.Limit(1, Duration.ofMinutes(1))));
        RateLimitInterceptor interceptor = new RateLimitInterceptor(enabled(rules));

        MockHttpServletRequest put = new MockHttpServletRequest("PUT", "/api/v1/businesses/mine");
        put.setRemoteAddr("1.2.3.4");
        assertThat(interceptor.preHandle(put, new MockHttpServletResponse(), new Object())).isTrue();

        MockHttpServletRequest putAgain = new MockHttpServletRequest("PUT", "/api/v1/businesses/mine");
        putAgain.setRemoteAddr("1.2.3.4");
        MockHttpServletResponse rejected = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(putAgain, rejected, new Object())).isFalse();
        assertThat(rejected.getStatus()).isEqualTo(429);

        // Khong match rule vi qua nhieu segment (khong cham vao certificate-review)
        MockHttpServletRequest deep = new MockHttpServletRequest("PUT",
                "/api/v1/businesses/certificates/abc/review");
        deep.setRemoteAddr("1.2.3.4");
        assertThat(interceptor.preHandle(deep, new MockHttpServletResponse(), new Object())).isTrue();
    }

    @Test
    void clientKhacNhau_coBucketRieng() throws Exception {
        RateLimitInterceptor interceptor = new RateLimitInterceptor(
                new RateLimitProperties(true, Map.of(),
                        new RateLimitProperties.Limit(1, Duration.ofMinutes(1))));

        MockHttpServletRequest ip1 = new MockHttpServletRequest("POST", "/api/v1/x");
        ip1.setRemoteAddr("1.1.1.1");
        MockHttpServletRequest ip2 = new MockHttpServletRequest("POST", "/api/v1/x");
        ip2.setRemoteAddr("2.2.2.2");

        assertThat(interceptor.preHandle(ip1, new MockHttpServletResponse(), new Object())).isTrue();
        assertThat(interceptor.preHandle(ip2, new MockHttpServletResponse(), new Object())).isTrue();
        assertThat(interceptor.preHandle(ip1, new MockHttpServletResponse(), new Object())).isFalse();
    }
}

