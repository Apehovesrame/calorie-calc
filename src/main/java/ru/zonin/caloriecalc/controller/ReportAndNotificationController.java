package ru.zonin.caloriecalc.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.zonin.caloriecalc.domain.entity.UserEntity;
import ru.zonin.caloriecalc.domain.enums.ReportFormat;
import ru.zonin.caloriecalc.dto.DiaryAndTrackingDtos;
import ru.zonin.caloriecalc.exception.BusinessValidationException;
import ru.zonin.caloriecalc.security.AuthenticatedUserPrincipal;
import ru.zonin.caloriecalc.service.AuthAndProfileService;
import ru.zonin.caloriecalc.service.DiaryAndTrackingService;
import ru.zonin.caloriecalc.service.EmailNotificationService;
import ru.zonin.caloriecalc.service.ReportService;

import java.time.LocalDate;

@RestController
@RequestMapping("/api")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "7. Отчёты (Excel / PDF) и E-mail уведомления", description = "Выгрузка сводных отчётов из PostgreSQL и отправка писем пользователям")
public class ReportAndNotificationController {

    private final ReportService reportService;
    private final DiaryAndTrackingService diaryService;
    private final AuthAndProfileService profileService;
    private final EmailNotificationService emailService;

    public ReportAndNotificationController(
        ReportService reportService,
        DiaryAndTrackingService diaryService,
        AuthAndProfileService profileService,
        EmailNotificationService emailService
    ) {
        this.reportService = reportService;
        this.diaryService = diaryService;
        this.profileService = profileService;
        this.emailService = emailService;
    }

    @GetMapping("/reports/export")
    @Operation(
        summary = "Экспорт сводного отчёта в Excel (.xlsx) или PDF (.pdf)",
        description = "Формирует файл отчёта по рациону и КБЖУ за указанный период на основе данных PostgreSQL."
    )
    @ApiResponse(
        responseCode = "200",
        description = "Бинарный файл отчёта",
        content = @Content(mediaType = "application/octet-stream")
    )
    public ResponseEntity<byte[]> exportReport(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "Начало периода yyyy-MM-dd", example = "2026-11-22") @RequestParam String from,
        @Parameter(description = "Конец периода yyyy-MM-dd", example = "2026-11-29") @RequestParam String to,
        @Parameter(description = "Формат отчёта: xlsx или pdf", example = "xlsx") @RequestParam(defaultValue = "xlsx") String format
    ) {
        ReportFormat parsedFormat;
        try {
            parsedFormat = ReportFormat.valueOf(format.trim().toUpperCase());
        } catch (Exception ex) {
            throw new BusinessValidationException("Неподдерживаемый формат отчёта (используйте xlsx или pdf)");
        }

        byte[] bytes;
        MediaType mediaType;
        String ext;
        if (parsedFormat == ReportFormat.XLSX) {
            bytes = reportService.generateExcelReport(principal.userId(), from, to);
            mediaType = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            ext = "xlsx";
        } else {
            bytes = reportService.generatePdfReport(principal.userId(), from, to);
            mediaType = MediaType.APPLICATION_PDF;
            ext = "pdf";
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.setContentDisposition(
            ContentDisposition.attachment().filename("calorie_report_" + from + "_" + to + "." + ext).build()
        );
        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    @GetMapping("/notifications/preferences")
    @Operation(summary = "Получить настройки уведомлений пользователя")
    public ResponseEntity<DiaryAndTrackingDtos.NotificationPreferencesDto> getNotificationPreferences(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return ResponseEntity.ok(profileService.getNotificationPreferences(principal.userId()));
    }

    @PutMapping("/notifications/preferences")
    @Operation(summary = "Обновить расписание уведомлений (приёмы пищи, вода, активность, вес, e-mail)")
    public ResponseEntity<DiaryAndTrackingDtos.NotificationPreferencesDto> updateNotificationPreferences(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody DiaryAndTrackingDtos.NotificationPreferencesDto request
    ) {
        return ResponseEntity.ok(profileService.updateNotificationPreferences(principal.userId(), request));
    }

    @PostMapping("/notifications/send-digest")
    @Operation(summary = "Отправить e-mail сводку по питанию за выбранную дату")
    public ResponseEntity<DiaryAndTrackingDtos.NotificationStatusDto> sendDigestEmail(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "Дата yyyy-MM-dd (по умолчанию сегодня)") @RequestParam(required = false) String date
    ) {
        String targetDate = (date == null || date.isBlank()) ? LocalDate.now().toString() : date.trim();
        UserEntity user = profileService.findUser(principal.userId());
        var summaries = diaryService.getDailySummaries(principal.userId(), targetDate, targetDate);
        DiaryAndTrackingDtos.DailySummaryDto summary = summaries.isEmpty()
            ? new DiaryAndTrackingDtos.DailySummaryDto(targetDate, 0, 0, 0, 0, 0, 0)
            : summaries.get(0);
        return ResponseEntity.ok(emailService.sendDailyDigestEmail(user, summary));
    }
}
