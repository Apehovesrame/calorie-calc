package ru.zonin.caloriecalc.service;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.zonin.caloriecalc.domain.entity.BodyMeasurementEntity;
import ru.zonin.caloriecalc.domain.entity.UserEntity;
import ru.zonin.caloriecalc.domain.enums.ActivityLevel;
import ru.zonin.caloriecalc.domain.enums.FitnessGoal;
import ru.zonin.caloriecalc.domain.enums.Gender;
import ru.zonin.caloriecalc.domain.enums.MealType;
import ru.zonin.caloriecalc.domain.enums.UserRole;
import ru.zonin.caloriecalc.dto.AuthDtos;
import ru.zonin.caloriecalc.dto.DiaryAndTrackingDtos;
import ru.zonin.caloriecalc.dto.ProfileDtos;
import ru.zonin.caloriecalc.exception.BusinessValidationException;
import ru.zonin.caloriecalc.exception.ConflictException;
import ru.zonin.caloriecalc.exception.ForbiddenOperationException;
import ru.zonin.caloriecalc.exception.ResourceNotFoundException;
import ru.zonin.caloriecalc.repository.BodyMeasurementRepository;
import ru.zonin.caloriecalc.repository.UserRepository;
import ru.zonin.caloriecalc.security.JwtService;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Сервис аутентификации, управления профилем пользователя и администрирования учётных записей.
 */
@Service
public class AuthAndProfileService {

    private final UserRepository userRepository;
    private final BodyMeasurementRepository measurementRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final NutritionCalculationService nutritionService;
    private final EmailNotificationService emailService;

    public AuthAndProfileService(
        UserRepository userRepository,
        BodyMeasurementRepository measurementRepository,
        PasswordEncoder passwordEncoder,
        JwtService jwtService,
        NutritionCalculationService nutritionService,
        EmailNotificationService emailService
    ) {
        this.userRepository = userRepository;
        this.measurementRepository = measurementRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.nutritionService = nutritionService;
        this.emailService = emailService;
    }

    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        UserEntity user = userRepository.findByEmailIgnoreCase(request.email().trim())
            .orElseThrow(() -> new BadCredentialsException("Неверный email или пароль"));

        if (!user.isActive()) {
            throw new ForbiddenOperationException("Учётная запись заблокирована администратором");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Неверный email или пароль");
        }

        String token = jwtService.generateToken(user);
        return new AuthDtos.AuthResponse(token, toDto(user));
    }

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest request) {
        String cleanEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(cleanEmail)) {
            throw new ConflictException("Пользователь с email " + cleanEmail + " уже зарегистрирован");
        }
        if (!hasLetterAndDigit(request.password())) {
            throw new BusinessValidationException("Пароль должен содержать как минимум одну букву и одну цифру");
        }

        UserEntity user = new UserEntity();
        user.setEmail(cleanEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setRole(UserRole.USER);
        user.setActive(true);
        user.setOnboardingCompleted(false);
        user.setCreatedAtIso(LocalDate.now().toString());

        UserEntity saved = userRepository.save(user);
        emailService.sendWelcomeEmail(saved);
        String token = jwtService.generateToken(saved);
        return new AuthDtos.AuthResponse(token, toDto(saved));
    }

    @Transactional(readOnly = true)
    public ProfileDtos.UserProfileDto getProfile(Long userId) {
        return toDto(findUser(userId));
    }

    @Transactional
    public ProfileDtos.UserProfileDto updateProfile(Long userId, ProfileDtos.UpdateProfileRequest req) {
        UserEntity user = findUser(userId);

        Gender gender = parseEnum(Gender.class, req.gender(), "пол");
        FitnessGoal goal = parseEnum(FitnessGoal.class, req.goal(), "цель");
        ActivityLevel activity = parseEnum(ActivityLevel.class, req.activityLevel(), "уровень активности");
        int ageYears = nutritionService.calculateAgeYears(req.birthDateIso(), LocalDate.now());

        boolean weightChanged = Double.compare(user.getWeightKg(), req.weightKg()) != 0;

        user.setFullName(req.fullName().trim());
        user.setGender(gender);
        user.setBirthDateIso(req.birthDateIso().trim());
        user.setHeightCm(req.heightCm());
        user.setWeightKg(req.weightKg());
        user.setTargetWeightKg(req.targetWeightKg());
        user.setGoal(goal);
        user.setActivityLevel(activity);
        user.setOnboardingCompleted(true);

        if (req.recalculateTargets()) {
            var targets = nutritionService.calculateDailyTargets(
                gender, ageYears, req.heightCm(), req.weightKg(), activity, goal
            );
            user.setDailyCaloriesTarget(targets.caloriesTarget());
            user.setProteinTargetG(targets.proteinTargetG());
            user.setFatTargetG(targets.fatTargetG());
            user.setCarbsTargetG(targets.carbsTargetG());
            user.setWaterTargetMl(targets.waterTargetMl());
        }

        UserEntity saved = userRepository.save(user);
        if (weightChanged) {
            BodyMeasurementEntity m = new BodyMeasurementEntity();
            m.setUser(saved);
            m.setDateIso(LocalDate.now().toString());
            m.setWeightKg(req.weightKg());
            m.fillMissingCircumferencesFrom(measurementRepository.findAllByUserIdOrderByDateIsoDescIdDesc(userId));
            measurementRepository.save(m);
        }
        return toDto(saved);
    }

    @Transactional
    public ProfileDtos.UserProfileDto updateMacroTargets(Long userId, ProfileDtos.MacroTargetsUpdateRequest req) {
        UserEntity user = findUser(userId);
        var macros = nutritionService.calculateMacrosFromPercent(
            req.dailyCaloriesTarget(), req.proteinPct(), req.fatPct(), req.carbsPct()
        );
        user.setDailyCaloriesTarget(req.dailyCaloriesTarget());
        user.setProteinTargetG(macros.proteinG());
        user.setFatTargetG(macros.fatG());
        user.setCarbsTargetG(macros.carbsG());
        user.setWaterTargetMl(req.waterTargetMl());
        return toDto(userRepository.save(user));
    }

    @Transactional
    public ProfileDtos.UserProfileDto updateMealDistribution(Long userId, ProfileDtos.MealDistributionRequest req) {
        UserEntity user = findUser(userId);
        int sum = 0;
        StringBuilder spec = new StringBuilder();
        for (MealType type : MealType.values()) {
            Integer val = req.distribution().get(type.name());
            if (val == null || val < 0 || val > 100) {
                throw new BusinessValidationException("Некорректная доля для приёма пищи " + type.name());
            }
            sum += val;
            if (!spec.isEmpty()) spec.append(",");
            spec.append(type.name()).append(":").append(val);
        }
        if (sum != 100) {
            throw new BusinessValidationException("Сумма долей приёмов пищи должна быть ровно 100% (сейчас " + sum + "%)");
        }
        user.setMealDistributionSpec(spec.toString());
        return toDto(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public ProfileDtos.BmiResultDto calculateUserBmi(Long userId, Double weightOverride, Integer heightOverride) {
        UserEntity user = findUser(userId);
        double weight = (weightOverride != null) ? weightOverride : user.getWeightKg();
        int height = (heightOverride != null) ? heightOverride : user.getHeightCm();
        if (weight < 30.0 || weight > 300.0 || height < 100 || height > 250) {
            throw new BusinessValidationException("Вес (30–300 кг) и рост (100–250 см) вне допустимых границ");
        }
        return nutritionService.calculateBmi(weight, height);
    }

    // --- Администрирование пользователей ---

    @Transactional(readOnly = true)
    public List<ProfileDtos.UserProfileDto> getAllUsers() {
        return userRepository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional
    public ProfileDtos.UserProfileDto updateUserRoleAndStatus(
        Long currentAdminId,
        Long targetUserId,
        ProfileDtos.AdminUserUpdateRequest req
    ) {
        UserEntity target = findUser(targetUserId);
        UserRole newRole = parseEnum(UserRole.class, req.role(), "роль");
        if (currentAdminId.equals(targetUserId) && (!req.isActive() || newRole != UserRole.ADMIN)) {
            throw new BusinessValidationException("Администратор не может заблокировать или понизить собственную учётную запись");
        }
        target.setRole(newRole);
        target.setActive(req.isActive());
        return toDto(userRepository.save(target));
    }

    @Transactional
    public void deleteUserByAdmin(Long currentAdminId, Long targetUserId) {
        if (currentAdminId.equals(targetUserId)) {
            throw new BusinessValidationException("Нельзя удалить собственную учётную запись администратора");
        }
        if (!userRepository.existsById(targetUserId)) {
            throw new ResourceNotFoundException("Пользователь с ID " + targetUserId + " не найден");
        }
        userRepository.deleteById(targetUserId);
    }

    @Transactional(readOnly = true)
    public DiaryAndTrackingDtos.NotificationPreferencesDto getNotificationPreferences(Long userId) {
        UserEntity user = findUser(userId);
        return parseNotificationPrefs(user.getNotificationPrefsSpec(), user.isEmailDigestEnabled());
    }

    @Transactional
    public DiaryAndTrackingDtos.NotificationPreferencesDto updateNotificationPreferences(
        Long userId,
        DiaryAndTrackingDtos.NotificationPreferencesDto req
    ) {
        UserEntity user = findUser(userId);
        List<String> cleanWaterTimes = req.waterTimes().stream()
            .map(String::trim)
            .filter(s -> !s.isBlank())
            .distinct()
            .limit(12)
            .toList();
        if (cleanWaterTimes.isEmpty()) {
            throw new BusinessValidationException("Укажите хотя бы одно время для напоминания о воде");
        }
        user.setEmailDigestEnabled(req.emailDigestEnabled());
        user.setNotificationPrefsSpec(encodeNotificationPrefs(
            new DiaryAndTrackingDtos.NotificationPreferencesDto(
                req.breakfastEnabled(), req.breakfastTime().trim(),
                req.snackEnabled(), req.snackTime().trim(),
                req.lunchEnabled(), req.lunchTime().trim(),
                req.dinnerEnabled(), req.dinnerTime().trim(),
                req.waterEnabled(), cleanWaterTimes,
                req.activityEnabled(), req.activityTime().trim(),
                req.weighInEnabled(), req.weighInDayOfWeek(), req.weighInTime().trim(),
                req.emailDigestEnabled()
            )
        ));
        userRepository.save(user);
        return parseNotificationPrefs(user.getNotificationPrefsSpec(), user.isEmailDigestEnabled());
    }

    private DiaryAndTrackingDtos.NotificationPreferencesDto parseNotificationPrefs(
        String spec,
        boolean emailDigestFallback
    ) {
        DiaryAndTrackingDtos.NotificationPreferencesDto def =
            DiaryAndTrackingDtos.NotificationPreferencesDto.defaults(emailDigestFallback);
        if (spec == null || spec.isBlank()) {
            return def;
        }
        Map<String, String> map = new LinkedHashMap<>();
        for (String part : spec.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0 && eq < part.length() - 1) {
                map.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
            }
        }
        boolean breakfastEn = parsePrefBool(map.get("breakfast"), def.breakfastEnabled());
        String breakfastTm = parsePrefTime(map.get("breakfast"), def.breakfastTime());
        boolean snackEn = parsePrefBool(map.get("snack"), def.snackEnabled());
        String snackTm = parsePrefTime(map.get("snack"), def.snackTime());
        boolean lunchEn = parsePrefBool(map.get("lunch"), def.lunchEnabled());
        String lunchTm = parsePrefTime(map.get("lunch"), def.lunchTime());
        boolean dinnerEn = parsePrefBool(map.get("dinner"), def.dinnerEnabled());
        String dinnerTm = parsePrefTime(map.get("dinner"), def.dinnerTime());
        boolean waterEn = parsePrefBool(map.get("water"), def.waterEnabled());
        List<String> waterTms = parsePrefTimeList(map.get("water"), def.waterTimes());
        boolean activityEn = parsePrefBool(map.get("activity"), def.activityEnabled());
        String activityTm = parsePrefTime(map.get("activity"), def.activityTime());

        boolean weighEn = def.weighInEnabled();
        int weighDay = def.weighInDayOfWeek();
        String weighTm = def.weighInTime();
        String weighRaw = map.get("weigh");
        if (weighRaw != null) {
            String[] seg = weighRaw.split("@");
            if (seg.length >= 3) {
                weighEn = "1".equals(seg[0]);
                try {
                    weighDay = Math.max(1, Math.min(7, Integer.parseInt(seg[1])));
                } catch (NumberFormatException ignored) {}
                if (seg[2].matches("^([01]\\d|2[0-3]):[0-5]\\d$")) weighTm = seg[2];
            }
        }
        boolean emailEn = map.containsKey("email") ? "1".equals(map.get("email")) : emailDigestFallback;
        return new DiaryAndTrackingDtos.NotificationPreferencesDto(
            breakfastEn, breakfastTm,
            snackEn, snackTm,
            lunchEn, lunchTm,
            dinnerEn, dinnerTm,
            waterEn, waterTms,
            activityEn, activityTm,
            weighEn, weighDay, weighTm,
            emailEn
        );
    }

    private String encodeNotificationPrefs(DiaryAndTrackingDtos.NotificationPreferencesDto dto) {
        return String.join(";",
            "breakfast=" + (dto.breakfastEnabled() ? "1" : "0") + "@" + dto.breakfastTime(),
            "snack=" + (dto.snackEnabled() ? "1" : "0") + "@" + dto.snackTime(),
            "lunch=" + (dto.lunchEnabled() ? "1" : "0") + "@" + dto.lunchTime(),
            "dinner=" + (dto.dinnerEnabled() ? "1" : "0") + "@" + dto.dinnerTime(),
            "water=" + (dto.waterEnabled() ? "1" : "0") + "@" + String.join(",", dto.waterTimes()),
            "activity=" + (dto.activityEnabled() ? "1" : "0") + "@" + dto.activityTime(),
            "weigh=" + (dto.weighInEnabled() ? "1" : "0") + "@" + dto.weighInDayOfWeek() + "@" + dto.weighInTime(),
            "email=" + (dto.emailDigestEnabled() ? "1" : "0")
        );
    }

    private boolean parsePrefBool(String raw, boolean fallback) {
        if (raw == null || !raw.contains("@")) return fallback;
        return "1".equals(raw.substring(0, raw.indexOf('@')));
    }

    private String parsePrefTime(String raw, String fallback) {
        if (raw == null || !raw.contains("@")) return fallback;
        String t = raw.substring(raw.indexOf('@') + 1).trim();
        return t.matches("^([01]\\d|2[0-3]):[0-5]\\d$") ? t : fallback;
    }

    private List<String> parsePrefTimeList(String raw, List<String> fallback) {
        if (raw == null || !raw.contains("@")) return fallback;
        String payload = raw.substring(raw.indexOf('@') + 1).trim();
        List<String> list = Arrays.stream(payload.split(","))
            .map(String::trim)
            .filter(s -> s.matches("^([01]\\d|2[0-3]):[0-5]\\d$"))
            .distinct()
            .toList();
        return list.isEmpty() ? fallback : list;
    }

    public UserEntity findUser(Long userId) {
        return userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("Пользователь с ID " + userId + " не найден"));
    }

    public ProfileDtos.UserProfileDto toDto(UserEntity u) {
        return new ProfileDtos.UserProfileDto(
            u.getId(),
            u.getEmail(),
            u.getFullName(),
            u.getRole().name(),
            u.getGender().name(),
            u.getBirthDateIso(),
            u.getHeightCm(),
            u.getWeightKg(),
            u.getTargetWeightKg(),
            u.getGoal().name(),
            u.getActivityLevel().name(),
            u.getDailyCaloriesTarget(),
            u.getProteinTargetG(),
            u.getFatTargetG(),
            u.getCarbsTargetG(),
            u.getWaterTargetMl(),
            u.isActive()
        );
    }

    private static boolean hasLetterAndDigit(String s) {
        boolean letter = false;
        boolean digit = false;
        for (char c : s.toCharArray()) {
            if (Character.isLetter(c)) letter = true;
            if (Character.isDigit(c)) digit = true;
        }
        return letter && digit;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> enumType, String raw, String fieldLabel) {
        try {
            return Enum.valueOf(enumType, raw.trim().toUpperCase());
        } catch (Exception ex) {
            throw new BusinessValidationException("Недопустимое значение для поля «" + fieldLabel + "»: " + raw);
        }
    }
}
