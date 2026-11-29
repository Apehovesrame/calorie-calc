package ru.zonin.caloriecalc.security;

import ru.zonin.caloriecalc.domain.enums.UserRole;

/**
 * Представление аутентифицированного пользователя в {@code SecurityContextHolder}.
 */
public record AuthenticatedUserPrincipal(
    Long userId,
    String email,
    UserRole role
) {
}
