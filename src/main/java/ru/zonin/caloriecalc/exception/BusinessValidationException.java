package ru.zonin.caloriecalc.exception;

/**
 * Исключение бизнес-логической валидации (несоответствие данных логике работы сервера).
 */
public class BusinessValidationException extends RuntimeException {
    public BusinessValidationException(String message) {
        super(message);
    }
}
