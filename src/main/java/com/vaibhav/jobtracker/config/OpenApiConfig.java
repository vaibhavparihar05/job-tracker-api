package com.vaibhav.jobtracker.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI jobTrackerOpenApi() {
        SecurityScheme bearerScheme = new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
                .description("Paste the JWT returned by /api/auth/register or /api/auth/login");

        return new OpenAPI()
                .info(new Info()
                        .title("Job Application Tracker API")
                        .version("0.1.0")
                        .description("Track job applications end to end: status pipeline, "
                                + "follow-up dates, search, filtering and stats. "
                                + "Actively developed (v0.1).")
                        .contact(new Contact()
                                .name("Vaibhav Parihar")
                                .url("https://github.com/vaibhavparihar05")))
                .components(new Components().addSecuritySchemes("bearerAuth", bearerScheme))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
