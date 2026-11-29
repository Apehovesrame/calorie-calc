package ru.zonin.caloriecalc.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.zonin.caloriecalc.dto.ProfileDtos;
import ru.zonin.caloriecalc.security.AuthenticatedUserPrincipal;
import ru.zonin.caloriecalc.service.AuthAndProfileService;

@RestController
@RequestMapping("/api/profile")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "2. Личный кабинет и ИМТ", description = "Профиль, расчёт суточной нормы ККБЖУ, настройка приёмов пищи и калькулятор ИМТ")
public class ProfileController {

    private final AuthAndProfileService profileService;

    public ProfileController(AuthAndProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/me")
    @Operation(summary = "Получить профиль текущего пользователя")
    @ApiResponse(responseCode = "200", description = "Профиль успешно получен")
    public ResponseEntity<ProfileDtos.UserProfileDto> getProfile(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return ResponseEntity.ok(profileService.getProfile(principal.userId()));
    }

    @PutMapping("/me")
    @Operation(summary = "Обновить антропометрию и цель", description = "Обновляет параметры тела, цель и при recalculateTargets=true пересчитывает норму ККБЖУ по Миффлину — Сан Жеору.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Профиль обновлён"),
        @ApiResponse(responseCode = "400", description = "Ошибка форматной валидации"),
        @ApiResponse(responseCode = "422", description = "Ошибка бизнес-валидации (возраст/перечисления)")
    })
    public ResponseEntity<ProfileDtos.UserProfileDto> updateProfile(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody ProfileDtos.UpdateProfileRequest request
    ) {
        return ResponseEntity.ok(profileService.updateProfile(principal.userId(), request));
    }

    @PutMapping("/targets")
    @Operation(summary = "Ручная настройка суточных норм КБЖУ", description = "Проверяет, что сумма процентов Б+Ж+У равна 100%, и сохраняет целевые граммы.")
    public ResponseEntity<ProfileDtos.UserProfileDto> updateMacroTargets(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody ProfileDtos.MacroTargetsUpdateRequest request
    ) {
        return ResponseEntity.ok(profileService.updateMacroTargets(principal.userId(), request));
    }

    @PutMapping("/meal-distribution")
    @Operation(summary = "Настроить распределение калорий по приёмам пищи")
    public ResponseEntity<ProfileDtos.UserProfileDto> updateMealDistribution(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody ProfileDtos.MealDistributionRequest request
    ) {
        return ResponseEntity.ok(profileService.updateMealDistribution(principal.userId(), request));
    }

    @GetMapping("/bmi")
    @Operation(summary = "Калькулятор ИМТ", description = "Рассчитывает ИМТ по параметрам профиля или по переданным weightKg/heightCm.")
    public ResponseEntity<ProfileDtos.BmiResultDto> calculateBmi(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "Вес для расчёта (кг)", example = "78.5") @RequestParam(required = false) Double weightKg,
        @Parameter(description = "Рост для расчёта (см)", example = "181") @RequestParam(required = false) Integer heightCm
    ) {
        return ResponseEntity.ok(profileService.calculateUserBmi(principal.userId(), weightKg, heightCm));
    }
}
