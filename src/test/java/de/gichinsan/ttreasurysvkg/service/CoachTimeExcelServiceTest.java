package de.gichinsan.ttreasurysvkg.service;

import de.gichinsan.ttreasurysvkg.model.CoachTime;
import de.gichinsan.ttreasurysvkg.model.TrainType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CoachTimeExcelServiceTest {

    private final CoachTimeExcelService excelService = new CoachTimeExcelService();

    @Test
    void shouldImportWorkbookCreatedByCoachExport() throws Exception {
        byte[] workbookBytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Trainerzeiten");
            var header = sheet.createRow(1);
            header.createCell(0).setCellValue("Datum");
            header.createCell(1).setCellValue("Art der Einheit");
            header.createCell(2).setCellValue("Anzahl");
            header.createCell(3).setCellValue("Startzeit");
            header.createCell(4).setCellValue("Endezeit");

            var data = sheet.createRow(2);
            data.createCell(0).setCellValue("10.12.2026");
            data.createCell(1).setCellValue("Training");
            data.createCell(2).setCellValue(1.5);
            data.createCell(3).setCellValue("09:00:00");
            data.createCell(4).setCellValue("10:30:00");
            workbook.write(output);
            workbookBytes = output.toByteArray();
        }

        List<CoachTime> result = excelService.importCoachTimes(new ByteArrayInputStream(workbookBytes));

        assertEquals(1, result.size());
        CoachTime imported = result.get(0);
        assertEquals(LocalDate.of(2026, 12, 10),
                imported.getTrainDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate());
        assertEquals(TrainType.Training, imported.getTrainType());
        assertEquals(LocalTime.of(9, 0), imported.getStartTime());
        assertEquals(LocalTime.of(10, 30), imported.getEndTime());
    }

    @Test
    void shouldRejectInvalidTrainingTypeWithExcelRowNumber() throws Exception {
        byte[] workbookBytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Trainerzeiten");
            var header = sheet.createRow(1);
            header.createCell(0).setCellValue("Datum");
            header.createCell(1).setCellValue("Art der Einheit");
            header.createCell(3).setCellValue("Startzeit");
            header.createCell(4).setCellValue("Endezeit");

            var data = sheet.createRow(2);
            data.createCell(0).setCellValue("10.12.2026");
            data.createCell(1).setCellValue("Unbekannt");
            data.createCell(3).setCellValue("09:00:00");
            data.createCell(4).setCellValue("10:30:00");
            workbook.write(output);
            workbookBytes = output.toByteArray();
        }

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> excelService.importCoachTimes(new ByteArrayInputStream(workbookBytes)));

        org.junit.jupiter.api.Assertions.assertTrue(exception.getMessage().contains("Zeile 3"));
    }
}
