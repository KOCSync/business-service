package com.influencer.business.api;

import com.influencer.business.api.security.BusinessInternalProperties;
import com.influencer.business.api.security.WebSecurityProperties;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Điểm neo @SpringBootConfiguration cho @WebMvcTest trong module api
 * (app thật nằm ở module apps). Slice WebMvcTest chỉ nạp controller/advice/WebMvcConfigurer.
 */
@SpringBootApplication
@EnableConfigurationProperties({WebSecurityProperties.class, BusinessInternalProperties.class})
public class ApiTestApplication {
}
