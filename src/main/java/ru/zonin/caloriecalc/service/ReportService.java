package ru.zonin.caloriecalc.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.zonin.caloriecalc.domain.entity.DiaryEntryEntity;
import ru.zonin.caloriecalc.domain.entity.UserEntity;
import ru.zonin.caloriecalc.dto.DiaryAndTrackingDtos;
import ru.zonin.caloriecalc.exception.BusinessValidationException;
import ru.zonin.caloriecalc.repository.DiaryEntryRepository;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Сервис формирования сводных отчётов из PostgreSQL в форматах Excel (.xlsx) и PDF (.pdf).
 */
@Service
public class ReportService {

    private final DiaryEntryRepository diaryRepository;
    private final DiaryAndTrackingService diaryAndTrackingService;
    private final AuthAndProfileService authAndProfileService;

    public ReportService(
        DiaryEntryRepository diaryRepository,
        DiaryAndTrackingService diaryAndTrackingService,
        AuthAndProfileService authAndProfileService
    ) {
        this.diaryRepository = diaryRepository;
        this.diaryAndTrackingService = diaryAndTrackingService;
        this.authAndProfileService = authAndProfileService;
    }

    @Transactional(readOnly = true)
    public byte[] generateExcelReport(Long userId, String fromIso, String toIso) {
        validatePeriod(fromIso, toIso);
        UserEntity user = authAndProfileService.findUser(userId);
        List<DiaryAndTrackingDtos.DailySummaryDto> summaries = diaryAndTrackingService.getDailySummaries(userId, fromIso, toIso);
        List<DiaryEntryEntity> entries = diaryRepository
            .findAllByUserIdAndDateIsoBetweenOrderByDateIsoDescTimeHhMmDescIdDesc(userId, fromIso, toIso);

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle headerStyle = workbook.createCellStyle();
            org.apache.poi.ss.usermodel.Font boldFont = workbook.createFont();
            boldFont.setBold(true);
            boldFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(boldFont);
            headerStyle.setFillForegroundColor(IndexedColors.TEAL.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Лист 1: Сводка по дням
            Sheet summarySheet = workbook.createSheet("Сводка по дням");
            Row meta0 = summarySheet.createRow(0);
            meta0.createCell(0).setCellValue("CalorieCalc — Сводный отчёт по питанию");
            Row meta1 = summarySheet.createRow(1);
            meta1.createCell(0).setCellValue("Пользователь: " + user.getFullName() + " (" + user.getEmail() + ")");
            Row meta2 = summarySheet.createRow(2);
            meta2.createCell(0).setCellValue("Период: " + fromIso + " — " + toIso + " | Норма: " + user.getDailyCaloriesTarget() + " ккал");

            String[] sumHeaders = {"Дата", "Калории (ккал)", "Белки (г)", "Жиры (г)", "Углеводы (г)", "Вода (мл)", "Позиций"};
            Row sumHeaderRow = summarySheet.createRow(4);
            for (int i = 0; i < sumHeaders.length; i++) {
                var cell = sumHeaderRow.createCell(i);
                cell.setCellValue(sumHeaders[i]);
                cell.setCellStyle(headerStyle);
            }

            int rIdx = 5;
            for (DiaryAndTrackingDtos.DailySummaryDto s : summaries) {
                Row row = summarySheet.createRow(rIdx++);
                row.createCell(0).setCellValue(s.dateIso());
                row.createCell(1).setCellValue(s.totalCalories());
                row.createCell(2).setCellValue(s.totalProtein());
                row.createCell(3).setCellValue(s.totalFat());
                row.createCell(4).setCellValue(s.totalCarbs());
                row.createCell(5).setCellValue(s.totalWaterMl());
                row.createCell(6).setCellValue(s.entriesCount());
            }
            for (int i = 0; i < sumHeaders.length; i++) {
                summarySheet.setColumnWidth(i, 20 * 256);
            }

            // Лист 2: Детализация приёмов пищи
            Sheet detailsSheet = workbook.createSheet("Приёмы пищи");
            String[] detHeaders = {"Дата", "Время", "Приём пищи", "Блюдо/Продукт", "Тип", "Вес (г)", "Ккал", "Белки", "Жиры", "Углеводы"};
            Row detHeaderRow = detailsSheet.createRow(0);
            for (int i = 0; i < detHeaders.length; i++) {
                var cell = detHeaderRow.createCell(i);
                cell.setCellValue(detHeaders[i]);
                cell.setCellStyle(headerStyle);
            }
            int dIdx = 1;
            for (DiaryEntryEntity e : entries) {
                Row row = detailsSheet.createRow(dIdx++);
                row.createCell(0).setCellValue(e.getDateIso());
                row.createCell(1).setCellValue(e.getTimeHhMm());
                row.createCell(2).setCellValue(e.getMealType().getDisplayName());
                row.createCell(3).setCellValue(e.getItemName());
                row.createCell(4).setCellValue(e.getItemType().name());
                row.createCell(5).setCellValue(e.getWeightGrams());
                row.createCell(6).setCellValue(e.getCalories());
                row.createCell(7).setCellValue(e.getProtein());
                row.createCell(8).setCellValue(e.getFat());
                row.createCell(9).setCellValue(e.getCarbs());
            }
            for (int i = 0; i < detHeaders.length; i++) {
                detailsSheet.setColumnWidth(i, i == 3 ? 34 * 256 : 15 * 256);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Ошибка генерации Excel-отчёта: " + ex.getMessage(), ex);
        }
    }

    @Transactional(readOnly = true)
    public byte[] generatePdfReport(Long userId, String fromIso, String toIso) {
        validatePeriod(fromIso, toIso);
        UserEntity user = authAndProfileService.findUser(userId);
        List<DiaryAndTrackingDtos.DailySummaryDto> summaries = diaryAndTrackingService.getDailySummaries(userId, fromIso, toIso);
        List<DiaryEntryEntity> entries = diaryRepository
            .findAllByUserIdAndDateIsoBetweenOrderByDateIsoDescTimeHhMmDescIdDesc(userId, fromIso, toIso);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 40, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            BaseFont baseFont = resolveCyrillicBaseFont();
            Font titleFont = new Font(baseFont, 16, Font.BOLD, new Color(13, 148, 136));
            Font headingFont = new Font(baseFont, 12, Font.BOLD, Color.BLACK);
            Font bodyFont = new Font(baseFont, 10, Font.NORMAL, Color.DARK_GRAY);
            Font tableHeaderFont = new Font(baseFont, 9, Font.BOLD, Color.WHITE);

            Paragraph title = new Paragraph("CalorieCalc — Сводный отчёт по питанию", titleFont);
            title.setSpacingAfter(8f);
            doc.add(title);

            doc.add(new Paragraph("Пользователь: " + user.getFullName() + " (" + user.getEmail() + ")", bodyFont));
            doc.add(new Paragraph("Период: " + fromIso + " — " + toIso + " | Цель: " + user.getGoal().getDisplayName(), bodyFont));
            Paragraph norm = new Paragraph(
                String.format(
                    "Суточная норма: %d ккал (Белки: %d г, Жиры: %d г, Углеводы: %d г, Вода: %d мл)",
                    user.getDailyCaloriesTarget(), user.getProteinTargetG(), user.getFatTargetG(),
                    user.getCarbsTargetG(), user.getWaterTargetMl()
                ),
                bodyFont
            );
            norm.setSpacingAfter(14f);
            doc.add(norm);

            Paragraph sHeading = new Paragraph("Сводка по дням", headingFont);
            sHeading.setSpacingAfter(6f);
            doc.add(sHeading);

            PdfPTable sumTable = new PdfPTable(6);
            sumTable.setWidthPercentage(100f);
            addPdfHeaderRow(sumTable, tableHeaderFont, "Дата", "Ккал", "Белки", "Жиры", "Углеводы", "Вода");
            for (DiaryAndTrackingDtos.DailySummaryDto s : summaries) {
                sumTable.addCell(new Phrase(s.dateIso(), bodyFont));
                sumTable.addCell(new Phrase(String.format("%.1f", s.totalCalories()), bodyFont));
                sumTable.addCell(new Phrase(String.format("%.1f г", s.totalProtein()), bodyFont));
                sumTable.addCell(new Phrase(String.format("%.1f г", s.totalFat()), bodyFont));
                sumTable.addCell(new Phrase(String.format("%.1f г", s.totalCarbs()), bodyFont));
                sumTable.addCell(new Phrase(s.totalWaterMl() + " мл", bodyFont));
            }
            doc.add(sumTable);

            Paragraph dHeading = new Paragraph("Детализация приёмов пищи", headingFont);
            dHeading.setSpacingBefore(14f);
            dHeading.setSpacingAfter(6f);
            doc.add(dHeading);

            PdfPTable detTable = new PdfPTable(new float[]{2.0f, 1.4f, 2.0f, 4.0f, 1.4f, 1.6f});
            detTable.setWidthPercentage(100f);
            addPdfHeaderRow(detTable, tableHeaderFont, "Дата", "Время", "Приём", "Блюдо/Продукт", "Масса", "Ккал");
            for (DiaryEntryEntity e : entries) {
                detTable.addCell(new Phrase(e.getDateIso(), bodyFont));
                detTable.addCell(new Phrase(e.getTimeHhMm(), bodyFont));
                detTable.addCell(new Phrase(e.getMealType().getDisplayName(), bodyFont));
                detTable.addCell(new Phrase(e.getItemName(), bodyFont));
                detTable.addCell(new Phrase(String.format("%.0f г", e.getWeightGrams()), bodyFont));
                detTable.addCell(new Phrase(String.format("%.1f", e.getCalories()), bodyFont));
            }
            doc.add(detTable);

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Ошибка генерации PDF-отчёта: " + ex.getMessage(), ex);
        }
    }

    private void addPdfHeaderRow(PdfPTable table, Font headerFont, String... titles) {
        for (String t : titles) {
            PdfPCell cell = new PdfPCell(new Phrase(t, headerFont));
            cell.setBackgroundColor(new Color(13, 148, 136));
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            cell.setPadding(5f);
            table.addCell(cell);
        }
    }

    private BaseFont resolveCyrillicBaseFont() {
        List<String> candidates = List.of(
            "C:\\Windows\\Fonts\\arial.ttf",
            "C:\\Windows\\Fonts\\segoeui.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
        );
        for (String path : candidates) {
            try {
                if (Files.exists(Path.of(path))) {
                    return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
                }
            } catch (Exception ignored) {
            }
        }
        try {
            return BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
        } catch (Exception ex) {
            throw new IllegalStateException("Не удалось инициализировать шрифт PDF", ex);
        }
    }

    private void validatePeriod(String fromIso, String toIso) {
        LocalDate from;
        LocalDate to;
        try {
            from = LocalDate.parse(fromIso.trim());
            to = LocalDate.parse(toIso.trim());
        } catch (Exception ex) {
            throw new BusinessValidationException("Некорректный формат дат периода (ожидается yyyy-MM-dd)");
        }
        if (from.isAfter(to)) {
            throw new BusinessValidationException("Дата начала периода не может быть позже даты окончания");
        }
        if (ChronoUnit.DAYS.between(from, to) > 366) {
            throw new BusinessValidationException("Максимальный период для формирования отчёта — 366 дней");
        }
    }
}
