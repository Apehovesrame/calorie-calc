package ru.zonin.caloriecalc.exception;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Глобальный обработчик ошибок REST API с унифицированным форматом ответа.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @Schema(description = "Единый формат ответа об ошибке API")
    public record ApiErrorResponse(
        @Schema(description = "Временная метка ошибки", example = "2026-11-29T18:30:00Z")
        Instant timestamp,
        @Schema(description = "HTTP-статус", example = "400")
        int status,
        @Schema(description = "Краткое название ошибки", example = "Ошибка валидации")
        String error,
        @Schema(description = "Детальное сообщение")
        String message,
        @Schema(description = "Ошибки по отдельным полям (если применимо)")
        Map<String, String> fieldErrors
    ) {}

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleBeanValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.put(fieldError.getField(), fieldError.getDefaultMessage());
        }
        String firstMsg = errors.values().stream().findFirst().orElse("Некорректный формат входных данных");
        return ResponseEntity.badRequest().body(
            new ApiErrorResponse(Instant.now(), 400, "Ошибка форматной валидации", firstMsg, errors)
        );
    }

    @ExceptionHandler(BusinessValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleBusinessValidation(BusinessValidationException ex) {
        return ResponseEntity.unprocessableContent().body(
            new ApiErrorResponse(Instant.now(), 422, "Ошибка бизнес-логики", ex.getMessage(), Map.of())
        );
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
            new ApiErrorResponse(Instant.now(), 404, "Ресурс не найден", ex.getMessage(), Map.of())
        );
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(ConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(
            new ApiErrorResponse(Instant.now(), 409, "Конфликт данных", ex.getMessage(), Map.of())
        );
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<ApiErrorResponse> handleForbidden(ForbiddenOperationException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
            new ApiErrorResponse(Instant.now(), 403, "Доступ запрещён", ex.getMessage(), Map.of())
        );
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
            new ApiErrorResponse(Instant.now(), 401, "Ошибка авторизации", ex.getMessage(), Map.of())
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableJson(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(
            new ApiErrorResponse(Instant.now(), 400, "Некорректный JSON-запрос", "Проверьте формат полей запроса", Map.of())
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex) {
        ex.printStackTrace();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(
            new ApiErrorResponse(
                Instant.now(),
                500,
                "Внутренняя ошибка сервера",
                ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName(),
                Map.of()
            )
        );
    }
}
