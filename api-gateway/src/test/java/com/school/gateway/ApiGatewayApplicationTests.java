package com.school.gateway;

import com.school.gateway.config.JwtGatewayFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ApiGatewayApplicationTests {

    @Autowired
    private JwtGatewayFilter jwtGatewayFilter;

    @Test
    void contextLoadsAndOnlyLoginAndRegisterArePublic() {
        assertThat(jwtGatewayFilter.isPublic("/api/auth/login")).isTrue();
        assertThat(jwtGatewayFilter.isPublic("/api/auth/register/")).isTrue();
        assertThat(jwtGatewayFilter.isPublic("/api/auth/users")).isFalse();
        assertThat(jwtGatewayFilter.isPublic("/api/students")).isFalse();
        assertThat(jwtGatewayFilter.isPublic("/api/auth/login/../users")).isFalse();
    }
}
