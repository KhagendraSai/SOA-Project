package com.school.attendance.config;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

/**
 * Enables OpenFeign clients. Kept out of the main application class so that sliced tests
 * (@WebMvcTest / @DataJpaTest) do not try to create Feign clients.
 */
@Configuration
@EnableFeignClients(basePackages = "com.school.attendance.client")
public class OpenFeignConfig {
}
