package com.influencer.business.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Wiring cho application layer — lớp service trong core không phụ thuộc Spring,
 * nên được khai báo bean ở đây (khớp cách làm của identity-service hexagonal).
 */
@Configuration
public class UseCaseConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
