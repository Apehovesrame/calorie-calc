package ru.zonin.caloriecalc.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Конфигурация SpringDoc OpenAPI 3 / Swagger UI для документации REST API.
 */
@Configuration
@OpenAPIDefinition(
    info = @Info(
        title = "CalorieCalc REST API — Сервис расчёта калорийности блюд",
        version = "1.0.0",
        description = "Серверная часть курсового проекта по дисциплине «Разработка корпоративных приложений». "
            + "Обеспечивает авторизацию по ролям (USER/ADMIN), управление справочником продуктов, "
            + "конструктор рецептов с автоматическим расчётом КБЖУ, ведение дневника питания, "
            + "трекинг замеров и воды, экспорт отчётов в Excel (.xlsx) и PDF, а также отправку e-mail уведомлений.",
        contact = @Contact(
            name = "Зонин М.Д. (гр. ПИН-123)",
            email = "m.zonin@mail.ru"
        ),
        license = @License(name = "Educational Project — MI VLGU")
    ),
    servers = {
        @Server(url = "http://localhost:8080", description = "Локальный сервер Spring Boot"),
        @Server(url = "http://10.0.2.2:8080", description = "Доступ из Android-эмулятора")
    }
)
@SecurityScheme(
    name = "bearerAuth",
    type = SecuritySchemeType.HTTP,
    scheme = "bearer",
    bearerFormat = "JWT",
    description = "Передайте JWT-токен, полученный в POST /api/auth/login или /api/auth/register"
)
public class OpenApiConfig {

    @Bean
    public GroupedOpenApi publicAndUserApi() {
        return GroupedOpenApi.builder()
            .group("01-user-api")
            .displayName("Пользовательское API (Авторизация, Дневник, Рецепты, Отчёты)")
            .pathsToMatch("/api/auth/**", "/api/profile/**", "/api/products/**", "/api/categories/**",
                "/api/recipes/**", "/api/diary/**", "/api/tracking/**", "/api/reports/**", "/api/notifications/**")
            .build();
    }

    @Bean
    public GroupedOpenApi adminApi() {
        return GroupedOpenApi.builder()
            .group("02-admin-api")
            .displayName("Кабинет администратора (Справочник и Пользователи)")
            .pathsToMatch("/api/admin/**")
            .build();
    }
}
