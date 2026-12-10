package de.gichinsan.ttreasurysvkg.service;

import de.gichinsan.ttreasurysvkg.model.CoachTime;
import de.gichinsan.ttreasurysvkg.model.TrainType;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

@Service
public class CoachTimeExcelService {

    private static final DateTimeFormatter GERMAN_DATE_FORMAT = DateTimeFormatter.ofPattern("d.M.uuuu");

    public List<CoachTime> importCoachTimes(InputStream inputStream) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(inputStream)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new IllegalArgumentException("Die Excel-Datei enthält kein Tabellenblatt.");
            }

            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter dataFormatter = new DataFormatter(Locale.GERMANY);
            HeaderColumns columns = findHeader(sheet, dataFormatter);
            List<CoachTime> coachTimes = new ArrayList<>();

            for (int rowIndex = columns.rowIndex() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null || isEmpty(row, columns, dataFormatter)) {
                    continue;
                }

                try {
                    CoachTime coachTime = new CoachTime();
                    coachTime.setTrainDate(parseDate(row.getCell(columns.date()), dataFormatter));
                    coachTime.setTrainType(parseTrainType(row.getCell(columns.trainType()), dataFormatter));
                    coachTime.setStartTime(parseTime(row.getCell(columns.startTime()), dataFormatter));
                    coachTime.setEndTime(parseTime(row.getCell(columns.endTime()), dataFormatter));
                    coachTimes.add(coachTime);
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("Fehler in Zeile " + (rowIndex + 1) + ": " + ex.getMessage(), ex);
                }
            }

            if (coachTimes.isEmpty()) {
                throw new IllegalArgumentException("Die Excel-Datei enthält keine Trainingszeiten.");
            }
            return coachTimes;
        }
    }

    private HeaderColumns findHeader(Sheet sheet, DataFormatter dataFormatter) {
        for (int rowIndex = sheet.getFirstRowNum(); rowIndex <= Math.min(sheet.getLastRowNum(), 10); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }

            int date = -1;
            int trainType = -1;
            int startTime = -1;
            int endTime = -1;
            for (Cell cell : row) {
                String header = dataFormatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT);
                switch (header) {
                    case "datum" -> date = cell.getColumnIndex();
                    case "art der einheit", "trainingsart" -> trainType = cell.getColumnIndex();
                    case "startzeit" -> startTime = cell.getColumnIndex();
                    case "endezeit", "endzeit" -> endTime = cell.getColumnIndex();
                    default -> {
                    }
                }
            }

            if (date >= 0 && trainType >= 0 && startTime >= 0 && endTime >= 0) {
                return new HeaderColumns(rowIndex, date, trainType, startTime, endTime);
            }
        }
        throw new IllegalArgumentException(
                "Die Excel-Datei muss die Spalten Datum, Art der Einheit, Startzeit und Endezeit enthalten.");
    }

    private boolean isEmpty(Row row, HeaderColumns columns, DataFormatter dataFormatter) {
        return isBlank(row.getCell(columns.date()), dataFormatter)
                && isBlank(row.getCell(columns.trainType()), dataFormatter)
                && isBlank(row.getCell(columns.startTime()), dataFormatter)
                && isBlank(row.getCell(columns.endTime()), dataFormatter);
    }

    private boolean isBlank(Cell cell, DataFormatter dataFormatter) {
        return cell == null || dataFormatter.formatCellValue(cell).isBlank();
    }

    private Date parseDate(Cell cell, DataFormatter dataFormatter) {
        if (cell == null) {
            throw new IllegalArgumentException("Datum fehlt.");
        }

        LocalDate date;
        if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                && DateUtil.isCellDateFormatted(cell)) {
            date = DateUtil.getLocalDateTime(cell.getNumericCellValue()).toLocalDate();
        } else {
            String value = dataFormatter.formatCellValue(cell).trim();
            try {
                date = LocalDate.parse(value, GERMAN_DATE_FORMAT);
            } catch (DateTimeParseException ex) {
                try {
                    date = LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
                } catch (DateTimeParseException ignored) {
                    throw new IllegalArgumentException("Ungültiges Datum: " + value);
                }
            }
        }
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private TrainType parseTrainType(Cell cell, DataFormatter dataFormatter) {
        String value = cell == null ? "" : dataFormatter.formatCellValue(cell).trim();
        return List.of(TrainType.values()).stream()
                .filter(type -> type.name().equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Ungültige Trainingsart: " + value));
    }

    private LocalTime parseTime(Cell cell, DataFormatter dataFormatter) {
        if (cell == null) {
            throw new IllegalArgumentException("Uhrzeit fehlt.");
        }
        if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
            long secondsInDay = Math.round((cell.getNumericCellValue() % 1) * 24 * 60 * 60);
            return LocalTime.ofSecondOfDay(Math.floorMod(secondsInDay, 24 * 60 * 60));
        }

        String value = dataFormatter.formatCellValue(cell).trim();
        for (DateTimeFormatter formatter : List.of(
                DateTimeFormatter.ISO_LOCAL_TIME,
                DateTimeFormatter.ofPattern("H:mm"),
                DateTimeFormatter.ofPattern("H:mm:ss"))) {
            try {
                return LocalTime.parse(value, formatter);
            } catch (DateTimeParseException ignored) {
                // Try the next supported time format.
            }
        }
        throw new IllegalArgumentException("Ungültige Uhrzeit: " + value);
    }

    private record HeaderColumns(int rowIndex, int date, int trainType, int startTime, int endTime) {
    }
}
