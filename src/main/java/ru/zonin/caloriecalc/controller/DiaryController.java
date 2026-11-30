package ru.zonin.caloriecalc.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.zonin.caloriecalc.dto.DiaryAndTrackingDtos;
import ru.zonin.caloriecalc.security.AuthenticatedUserPrincipal;
import ru.zonin.caloriecalc.service.DiaryAndTrackingService;

import java.util.List;

@RestController
@RequestMapping("/api/diary")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "5. Дневник питания", description = "Учёт потреблённых продуктов и блюд, история приёмов пищи и сводка за день")
public class DiaryController {

    private final DiaryAndTrackingService diaryService;

    public DiaryController(DiaryAndTrackingService diaryService) {
        this.diaryService = diaryService;
    }

    @GetMapping
    @Operation(summary = "Записи дневника за указанную дату")
    public ResponseEntity<List<DiaryAndTrackingDtos.DiaryEntryDto>> getDiaryByDate(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "Дата в формате yyyy-MM-dd", example = "2026-11-29") @RequestParam String date
    ) {
        return ResponseEntity.ok(diaryService.getDiaryByDate(principal.userId(), date));
    }

    @GetMapping("/summary")
    @Operation(summary = "Сводка по питанию за период", description = "Возвращает агрегированные КБЖУ и воду по дням за указанный интервал.")
    public ResponseEntity<List<DiaryAndTrackingDtos.DailySummaryDto>> getDailySummaries(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "Начало периода yyyy-MM-dd", example = "2026-11-22") @RequestParam String from,
        @Parameter(description = "Конец периода yyyy-MM-dd", example = "2026-11-29") @RequestParam String to
    ) {
        return ResponseEntity.ok(diaryService.getDailySummaries(principal.userId(), from, to));
    }

    @PostMapping
    @Operation(summary = "Добавить продукт, блюдо или быстрые калории в дневник питания")
    public ResponseEntity<DiaryAndTrackingDtos.DiaryEntryDto> addDiaryEntry(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody DiaryAndTrackingDtos.CreateDiaryEntryRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(diaryService.addDiaryEntry(principal.userId(), request));
    }

    @PostMapping("/copy")
    @Operation(summary = "Скопировать весь день или отдельный приём пищи на другую дату")
    public ResponseEntity<List<DiaryAndTrackingDtos.DiaryEntryDto>> copyDiaryEntries(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody DiaryAndTrackingDtos.CopyDiaryRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(diaryService.copyDiaryEntries(principal.userId(), request));
    }

    @GetMapping("/insights")
    @Operation(summary = "Стрик, прогноз цели и индекс качества дня (0–100)")
    public ResponseEntity<DiaryAndTrackingDtos.DiaryInsightsDto> getDiaryInsights(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "Дата yyyy-MM-dd", example = "2026-11-30") @RequestParam String date
    ) {
        return ResponseEntity.ok(diaryService.getDiaryInsights(principal.userId(), date));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Изменить массу порции в записи дневника")
    public ResponseEntity<DiaryAndTrackingDtos.DiaryEntryDto> updateDiaryWeight(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @PathVariable Long id,
        @Valid @RequestBody DiaryAndTrackingDtos.UpdateDiaryWeightRequest request
    ) {
        return ResponseEntity.ok(diaryService.updateDiaryWeight(principal.userId(), id, request.weightGrams()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Удалить запись из дневника")
    public ResponseEntity<Void> deleteDiaryEntry(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @PathVariable Long id
    ) {
        diaryService.deleteDiaryEntry(principal.userId(), id);
        return ResponseEntity.noContent().build();
    }
}
