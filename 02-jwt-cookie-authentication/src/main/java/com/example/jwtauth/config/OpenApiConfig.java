package com.example.jwtauth.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.csrf.CsrfToken;

/* Title, description and the cookie security scheme shown in Swagger UI (/swagger-ui.html). */
@Configuration
public class OpenApiConfig {

    public static final String COOKIE_AUTH = "cookieAuth";

    static {
        // CsrfToken is injected by Spring Security, not sent by the client: hide it from GET /api/auth/csrf
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(CsrfToken.class);
    }

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("JWT Authentication API — HttpOnly Cookie + CSRF")
                        .version("1.0.0")
                        .description("1. GET /api/auth/csrf (sets the XSRF-TOKEN cookie). "
                                + "2. POST /api/auth/login: the browser stores the HttpOnly ACCESS_TOKEN cookie. "
                                + "3. Call the protected endpoints: Swagger UI is on the same origin, so the cookie "
                                + "is sent automatically and the CSRF header is added for you."))
                .components(new Components().addSecuritySchemes(COOKIE_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.COOKIE)
                        .name("ACCESS_TOKEN")))
                .addSecurityItem(new SecurityRequirement().addList(COOKIE_AUTH));
    }
}
