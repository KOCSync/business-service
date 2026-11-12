package com.influencer.business.api.security;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UserStatusFilterTest {

    private UserStatusFilter filter;
    private Optional<String> statusToReturn;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void setUpFilter(Optional<String> status) {
        this.statusToReturn = status;
        this.filter = new UserStatusFilter(userId -> statusToReturn);
    }

    private MockHttpServletRequest requestWithJwt() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("role", "business")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        return new MockHttpServletRequest();
    }

    private int runFilter(MockHttpServletRequest request) throws ServletException, IOException {
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] chainReached = {false};
        filter.doFilter(request, response,
                (req, res) -> chainReached[0] = true);
        return chainReached[0] ? 200 : response.getStatus();
    }

    @Test
    void filter_bannedAccount_returns403AndStopsChain() throws Exception {
        setUpFilter(Optional.of("banned"));

        int status = runFilter(requestWithJwt());

        assertThat(status).isEqualTo(403);
        assertThat(responseDetail()).isEqualTo("Tài khoản đã bị cấm vĩnh viễn");
    }

    @Test
    void filter_lockedAccount_returns403() throws Exception {
        setUpFilter(Optional.of("locked"));

        assertThat(runFilter(requestWithJwt())).isEqualTo(403);
    }

    @Test
    void filter_activeAccount_continuesChain() throws Exception {
        setUpFilter(Optional.of("active"));

        assertThat(runFilter(requestWithJwt())).isEqualTo(200);
    }

    /** Fail-open: identity lỗi/không tra được trạng thái → cho qua, không chặn mù. */
    @Test
    void filter_unknownStatus_continuesChain() throws Exception {
        setUpFilter(Optional.empty());

        assertThat(runFilter(requestWithJwt())).isEqualTo(200);
    }

    /** Token lạ không có subject UUID → filter không chặn, lớp authz phía sau chốt. */
    @Test
    void filter_nonUuidSubject_continuesChain() throws Exception {
        setUpFilter(Optional.of("banned"));
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "RS256").subject("not-a-uuid").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

        assertThat(runFilter(new MockHttpServletRequest())).isEqualTo(200);
    }

    /** Request public / internal (không JWT) — filter phải bỏ qua, không chặn. */
    @Test
    void filter_unauthenticatedRequest_continuesChain() throws Exception {
        setUpFilter(Optional.of("banned"));

        assertThat(runFilter(new MockHttpServletRequest())).isEqualTo(200);
    }

    private String responseDetail() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        try {
            filter.doFilter(requestWithJwt(), response, (req, res) -> {
            });
        } catch (ServletException | IOException e) {
            throw new IllegalStateException(e);
        }
        String body;
        try {
            body = response.getContentAsString(StandardCharsets.UTF_8);
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        int i = body.indexOf("\"detail\":\"");
        return body.substring(i + 10, body.lastIndexOf('"'));
    }
}
