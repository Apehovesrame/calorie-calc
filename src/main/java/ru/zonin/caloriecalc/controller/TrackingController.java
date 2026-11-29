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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.zonin.caloriecalc.dto.DiaryAndTrackingDtos;
import ru.zonin.caloriecalc.security.AuthenticatedUserPrincipal;
import ru.zonin.caloriecalc.service.DiaryAndTrackingService;

import java.util.List;

@RestController
@RequestMapping("/api/tracking")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "6. Водный баланс и замеры тела", description = "Учёт выпитой воды, веса и антропометрических замеров")
public class TrackingController {

    private final DiaryAndTrackingService trackingService;

    public TrackingController(DiaryAndTrackingService trackingService) {
        this.trackingService = trackingService;
    }

    @GetMapping("/water")
    @Operation(summary = "История потребления воды за дату")
    public ResponseEntity<List<DiaryAndTrackingDtos.WaterLogDto>> getWaterLogs(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "Дата yyyy-MM-dd", example = "2026-11-29") @RequestParam String date
    ) {
        return ResponseEntity.ok(trackingService.getWaterLogs(principal.userId(), date));
    }

    @PostMapping("/water")
    @Operation(summary = "Добавить запись воды (мл)")
    public ResponseEntity<DiaryAndTrackingDtos.WaterLogDto> addWater(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody DiaryAndTrackingDtos.AddWaterRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(trackingService.addWater(principal.userId(), request));
    }

    @PutMapping("/water")
    @Operation(summary = "Установить точный суточный объём воды (мл)")
    public ResponseEntity<List<DiaryAndTrackingDtos.WaterLogDto>> setWaterTotal(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody DiaryAndTrackingDtos.SetWaterRequest request
    ) {
        return ResponseEntity.ok(trackingService.setWaterTotal(principal.userId(), request));
    }

    @GetMapping("/measurements")
    @Operation(summary = "Список замеров тела и веса пользователя")
    public ResponseEntity<List<DiaryAndTrackingDtos.BodyMeasurementDto>> getMeasurements(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return ResponseEntity.ok(trackingService.getMeasurements(principal.userId()));
    }

    @PostMapping("/measurements")
    @Operation(summary = "Добавить новый замер тела и обновить вес")
    public ResponseEntity<DiaryAndTrackingDtos.BodyMeasurementDto> addMeasurement(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Valid @RequestBody DiaryAndTrackingDtos.AddMeasurementRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(trackingService.addMeasurement(principal.userId(), request));
    }

    @DeleteMapping("/water/{id}")
    @Operation(summary = "Удалить запись водного баланса по ID")
    public ResponseEntity<Void> deleteWaterLog(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "ID записи воды", example = "1") @PathVariable Long id
    ) {
        trackingService.deleteWaterLog(principal.userId(), id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/measurements/{id}")
    @Operation(summary = "Удалить замер тела по ID")
    public ResponseEntity<Void> deleteMeasurement(
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
        @Parameter(description = "ID замера тела", example = "1") @PathVariable Long id
    ) {
        trackingService.deleteMeasurement(principal.userId(), id);
        return ResponseEntity.noContent().build();
    }
}
