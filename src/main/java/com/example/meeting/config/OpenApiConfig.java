package com.example.meeting.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * The JWT travels in the HttpOnly accessToken cookie (or optional Authorization Bearer header).
 * Swagger UI automatically reads XSRF-TOKEN and copies it into X-XSRF-TOKEN because
 * springdoc.swagger-ui.csrf.enabled=true.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "FSD-19 Meeting Scheduling Management System API",
                version = "1.0.0",
                description = "Spring Boot JWT (HttpOnly Cookie + CSRF) + MongoDB backend with ORGANIZER/PARTICIPANT RBAC and overlap conflict rejection."
        )
)
@SecurityScheme(
        name = "csrfToken",
        type = SecuritySchemeType.APIKEY,
        in = SecuritySchemeIn.HEADER,
        paramName = "X-XSRF-TOKEN"
)
public class OpenApiConfig {
}
