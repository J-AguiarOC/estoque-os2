package com.estoque.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import org.springframework.context.annotation.Configuration;

/** Adiciona o botão "Authorize" no Swagger para informar usuário e senha. */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "Estoque e Ordens de Serviço", version = "1.1.0",
                description = "API de gestão de estoque e ordens de serviço. Use o botão Authorize com seu login."),
        security = @SecurityRequirement(name = "basicAuth"))
@SecurityScheme(name = "basicAuth", type = SecuritySchemeType.HTTP, scheme = "basic")
public class OpenApiConfig {
}
