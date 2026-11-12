package com.influencer.business.infra.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NotificationRestClientAdapterTest {

    @Test
    void propertiesBindDungInternalSecret() {
        Binder binder = new Binder(new MapConfigurationPropertySource(Map.of(
                "app.notification.base-url", "http://localhost:8089",
                "app.notification.internal-secret", "notif-secret"
        )));

        NotificationProperties properties = binder.bind(
                "app.notification", Bindable.of(NotificationProperties.class)).get();

        assertThat(properties.baseUrl()).isEqualTo("http://localhost:8089");
        assertThat(properties.internalSecret()).isEqualTo("notif-secret");
    }

    private static final NotificationProperties PROPS =
            new NotificationProperties("http://localhost:8089", "notif-secret");

    private MockRestServiceServer server;
    private NotificationRestClientAdapter adapter;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        adapter = new NotificationRestClientAdapter(builder, PROPS);
    }

    @Test
    void notifyProfileApproved_goiDuInternalApiDungSecretVaPayload() {
        UUID owner = UUID.randomUUID();
        server.expect(requestTo("http://localhost:8089/api/v1/internal/notifications/send"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Secret", "notif-secret"))
                .andExpect(jsonPath("$.userId").value(owner.toString()))
                .andExpect(jsonPath("$.type").value("BUSINESS_PROFILE_APPROVED"))
                .andExpect(jsonPath("$.email").value("owner@mocskin.vn"))
                .andExpect(jsonPath("$.title").value("Hồ sơ doanh nghiệp đã được duyệt"))
                .andRespond(withSuccess());

        adapter.notifyProfileApproved(owner, "owner@mocskin.vn", "Biz Co");

        server.verify();
    }

    @Test
    void notifyProfileRejected_goiDuCoReason() {
        UUID owner = UUID.randomUUID();
        server.expect(requestTo("http://localhost:8089/api/v1/internal/notifications/send"))
                .andExpect(jsonPath("$.type").value("BUSINESS_PROFILE_REJECTED"))
                .andExpect(jsonPath("$.body").value(org.hamcrest.Matchers.containsString("Thieu dia chi")))
                .andRespond(withSuccess());

        adapter.notifyProfileRejected(owner, "owner@mocskin.vn", "Biz Co", "Thieu dia chi");

        server.verify();
    }

    @Test
    void notificationServiceLoi500_khongLanVaoFlowBiz() {
        UUID owner = UUID.randomUUID();
        server.expect(requestTo("http://localhost:8089/api/v1/internal/notifications/send"))
                .andRespond(withServerError());

        adapter.notifyProfileApproved(owner, "owner@mocskin.vn", "Biz Co");

        server.verify(); // đã gọi — lỗi nuốt, không throw
    }

    @Test
    void thieuInternalSecret_failFast() {
        assertThatThrownBy(() -> new NotificationRestClientAdapter(RestClient.builder(),
                new NotificationProperties("http://localhost:8089", " ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("NOTIFICATION_INTERNAL_SECRET");
    }

    @Test
    void notifyKhongEmail_khongGuiFieldEmail() {
        UUID owner = UUID.randomUUID();
        server.expect(requestTo("http://localhost:8089/api/v1/internal/notifications/send"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andRespond(withSuccess());

        adapter.notifyProfileRejected(owner, null, "Biz Co", "nope");

        server.verify();
    }

    @Test
    void thieuBaseUrl_failFast() {
        assertThatThrownBy(() -> new NotificationProperties(" ", "s"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("NOTIFICATION_SERVICE_URL");
    }
}
