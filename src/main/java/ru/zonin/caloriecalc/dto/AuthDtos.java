package ru.zonin.caloriecalc.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO авторизации и регистрации пользователей.
 */
public final class AuthDtos {

    private AuthDtos() {}

    @Schema(description = "Запрос на вход в систему")
    public record LoginRequest(
        @Schema(description = "Электронная почта", example = "m.zonin@mail.ru")
        @NotBlank(message = "Email обязателен")
        @Email(message = "Некорректный формат email")
        String email,

        @Schema(description = "Пароль пользователя", example = "User123")
        @NotBlank(message = "Пароль обязателен")
        String password
    ) {}

    @Schema(description = "Запрос на регистрацию нового пользователя")
    public record RegisterRequest(
        @Schema(description = "Электронная почта", example = "student@mail.ru")
        @NotBlank(message = "Email обязателен")
        @Email(message = "Некорректный формат email")
        String email,

        @Schema(description = "Пароль (минимум 6 символов)", example = "Student123")
        @NotBlank(message = "Пароль обязателен")
        @Size(min = 6, max = 64, message = "Пароль должен быть от 6 до 64 символов")
        String password,

        @Schema(description = "Имя и фамилия пользователя", example = "Иван Петров")
        @NotBlank(message = "Имя обязательно")
        @Size(min = 2, max = 120, message = "Имя должно содержать от 2 до 120 символов")
        String fullName
    ) {}

    @Schema(description = "Ответ авторизации с JWT-токеном и профилем")
    public record AuthResponse(
        @Schema(description = "JWT Bearer токен")
        String token,
        @Schema(description = "Профиль авторизованного пользователя")
        ProfileDtos.UserProfileDto user
    ) {}
}
