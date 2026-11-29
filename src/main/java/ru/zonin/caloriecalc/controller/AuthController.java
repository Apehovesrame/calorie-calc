package ru.zonin.caloriecalc.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.zonin.caloriecalc.dto.AuthDtos;
import ru.zonin.caloriecalc.exception.GlobalExceptionHandler;
import ru.zonin.caloriecalc.service.AuthAndProfileService;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "1. Аутентификация", description = "Вход и регистрация пользователей с выдачей JWT-токена")
public class AuthController {

    private final AuthAndProfileService authAndProfileService;

    public AuthController(AuthAndProfileService authAndProfileService) {
        this.authAndProfileService = authAndProfileService;
    }

    @PostMapping("/login")
    @Operation(summary = "Вход в систему", description = "Проверяет email и пароль, возвращает JWT Bearer токен и профиль пользователя.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Успешная авторизация"),
        @ApiResponse(responseCode = "400", description = "Ошибка валидации входных полей",
            content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ApiErrorResponse.class))),
        @ApiResponse(responseCode = "401", description = "Неверный логин или пароль",
            content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ApiErrorResponse.class)))
    })
    public ResponseEntity<AuthDtos.AuthResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return ResponseEntity.ok(authAndProfileService.login(request));
    }

    @PostMapping("/register")
    @Operation(summary = "Регистрация нового пользователя", description = "Создаёт учётную запись с ролью USER, отправляет приветственное e-mail письмо и возвращает JWT.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Пользователь зарегистрирован"),
        @ApiResponse(responseCode = "409", description = "Email уже занят",
            content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ApiErrorResponse.class))),
        @ApiResponse(responseCode = "422", description = "Пароль не соответствует требованиям безопасности",
            content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ApiErrorResponse.class)))
    })
    public ResponseEntity<AuthDtos.AuthResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authAndProfileService.register(request));
    }
}
