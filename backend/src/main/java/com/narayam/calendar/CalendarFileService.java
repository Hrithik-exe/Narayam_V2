package com.narayam.calendar;

import com.narayam.audit.AuditLog;
import com.narayam.audit.AuditService;
import com.narayam.auth.AuthService;
import com.narayam.calendar.CalendarImportResult.RowError;
import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Calendar template and CSV/XLSX import. A real import saves every row or none. */
@Service
public class CalendarFileService {

    static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_UNZIPPED_BYTES = 10 * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 100;
    /** Header plus data, with room for blank lines. */
    private static final int MAX_LINES = CalendarEntryRules.MAX_DAYS * 2;

    private static final List<String> COLUMNS = List.of("date", "kollamYear", "kollamMonth",
            "kollamDay", "star1Id", "star1EndTime", "star2Id", "star2EndTime", "tithiEn",
            "tithiMl", "festivalEn", "festivalMl");

    private static final Logger log = LoggerFactory.getLogger(CalendarFileService.class);

    /** One non-blank data row; {@code bad} names columns whose cell could not be read. */
    record FileRow(int number, Map<String, String> values, Set<String> bad) {
    }

    record ParsedFile(String fileName, List<FileRow> rows) {
    }

    private final CalendarService calendar;
    private final NakshatraRepository nakshatras;
    private final KollavarshamMonthRepository months;
    private final AuditService audit;

    public CalendarFileService(CalendarService calendar, NakshatraRepository nakshatras,
            KollavarshamMonthRepository months, AuditService audit) {
        this.calendar = calendar;
        this.nakshatras = nakshatras;
        this.months = months;
        this.audit = audit;
    }

    /** Throws FORBIDDEN unless the user may write the calendar; saving nothing checks that. */
    public void requireWrite(AuthService.Principal actor) {
        calendar.saveAll(actor, List.of());
    }

    /** UTF-8 with a BOM, so Excel shows Malayalam. */
    public byte[] csvTemplate() {
        return (CsvCodec.BOM + CsvCodec.line(COLUMNS)).getBytes(StandardCharsets.UTF_8);
    }

    /** A text-formatted entry sheet, and a second sheet listing the month and star numbers. */
    public byte[] xlsxTemplate() {
        try (XSSFWorkbook book = new XSSFWorkbook();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet entry = book.createSheet("Calendar");
            CellStyle text = book.createCellStyle();
            text.setDataFormat(book.createDataFormat().getFormat("@"));
            Row header = entry.createRow(0);
            for (int i = 0; i < COLUMNS.size(); i++) {
                header.createCell(i).setCellValue(COLUMNS.get(i));
                entry.setDefaultColumnStyle(i, text);
                entry.setColumnWidth(i, 16 * 256);
            }
            entry.createFreezePane(0, 1);

            Sheet guide = book.createSheet("Guide");
            int line = 0;
            line = guideRow(guide, line, "date", "yyyy-MM-dd", "");
            line = guideRow(guide, line, "time", "HH:mm", "");
            for (Nakshatra n : nakshatras.findAllByOrderByIdAsc()) {
                line = guideRow(guide, line, "star " + n.getId(), n.getNameEn(), n.getNameMl());
            }
            for (KollavarshamMonth m : months.findAllByOrderByIdAsc()) {
                line = guideRow(guide, line, "month " + m.getId(), m.getNameEn(), m.getNameMl());
            }
            for (int i = 0; i < 3; i++) {
                guide.setColumnWidth(i, 18 * 256);
            }
            book.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int guideRow(Sheet sheet, int line, String first, String second, String third) {
        Row row = sheet.createRow(line);
        row.createCell(0).setCellValue(first);
        row.createCell(1).setCellValue(second);
        row.createCell(2).setCellValue(third);
        return line + 1;
    }

    /** Reads the file without touching the database. The extension picks the format. */
    static ParsedFile read(String originalName, byte[] bytes) {
        String name = originalName == null ? "" : originalName.substring(
                Math.max(originalName.lastIndexOf('/'), originalName.lastIndexOf('\\')) + 1);
        String lower = name.toLowerCase(Locale.ROOT);
        if (bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw invalidFile();
        }
        List<FileRow> rows;
        if (lower.endsWith(".csv")) {
            rows = readCsv(bytes);
        } else if (lower.endsWith(".xlsx")) {
            rows = readXlsx(bytes);
        } else {
            throw invalidFile();
        }
        if (rows.isEmpty() || rows.size() > CalendarEntryRules.MAX_DAYS) {
            throw invalidFile();
        }
        return new ParsedFile(name.length() > 200 ? name.substring(name.length() - 200) : name, rows);
    }

    private static List<FileRow> readCsv(byte[] bytes) {
        List<List<String>> records;
        try {
            // A new decoder reports bad bytes instead of replacing them
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (text.indexOf('\0') >= 0) {
                throw invalidFile();
            }
            records = CsvCodec.parse(text, MAX_LINES);
        } catch (CharacterCodingException | IllegalArgumentException e) {
            log.warn("Unreadable calendar CSV", e);
            throw invalidFile();
        }
        if (records.isEmpty()) {
            throw invalidFile();
        }
        List<String> header = header(records.getFirst());
        List<FileRow> rows = new ArrayList<>();
        for (int i = 1; i < records.size(); i++) {
            List<String> record = records.get(i);
            Map<String, String> values = new HashMap<>();
            for (int c = 0; c < record.size(); c++) {
                String value = record.get(c).strip();
                if (value.isEmpty()) {
                    continue;
                }
                if (c >= header.size()) {
                    throw invalidFile();
                }
                values.put(header.get(c), value);
            }
            if (!values.isEmpty()) {
                rows.add(new FileRow(i + 1, values, Set.of()));
            }
        }
        return rows;
    }

    private static List<String> header(List<String> cells) {
        List<String> header = new ArrayList<>(cells.stream().map(String::strip).toList());
        while (!header.isEmpty() && header.getLast().isEmpty()) {
            header.removeLast();
        }
        // An unknown or repeated column is refused, so a misspelt one cannot be silently ignored
        if (!header.contains("date") || !COLUMNS.containsAll(header)
                || new HashSet<>(header).size() != header.size()) {
            throw invalidFile();
        }
        return header;
    }

    private static List<FileRow> readXlsx(byte[] bytes) {
        checkZipSize(bytes);
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = book.getSheetAt(0);
            Row first = sheet.getRow(0);
            if (first == null) {
                throw invalidFile();
            }
            List<String> titles = new ArrayList<>();
            for (int c = 0; c < first.getLastCellNum(); c++) {
                Cell cell = first.getCell(c);
                titles.add(cell != null && cell.getCellType() == CellType.STRING
                        ? cell.getStringCellValue() : "");
            }
            List<String> header = header(titles);
            List<FileRow> rows = new ArrayList<>();
            for (Row row : sheet) {
                if (row.getRowNum() == 0) {
                    continue;
                }
                Map<String, String> values = new HashMap<>();
                Set<String> bad = new HashSet<>();
                for (Cell cell : row) {
                    if (cell.getCellType() == CellType.BLANK
                            || cell.getCellType() == CellType.STRING && cell.getStringCellValue().isBlank()) {
                        continue;
                    }
                    int c = cell.getColumnIndex();
                    if (c >= header.size() || header.get(c).isEmpty()) {
                        throw invalidFile();
                    }
                    String value = cellText(header.get(c), cell);
                    if (value == null) {
                        bad.add(header.get(c));
                    } else {
                        values.put(header.get(c), value);
                    }
                }
                if (!values.isEmpty() || !bad.isEmpty()) {
                    rows.add(new FileRow(row.getRowNum() + 1, values, bad));
                }
            }
            return rows;
        } catch (ApiException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            log.warn("Unreadable calendar workbook", e);
            throw invalidFile();
        }
    }

    /** Text of a cell, or null when it must not be used (formula, error, boolean, wrong date). */
    private static String cellText(String column, Cell cell) {
        if (cell.getCellType() == CellType.STRING) {
            return cell.getStringCellValue().strip();
        }
        if (cell.getCellType() != CellType.NUMERIC) {
            return null;
        }
        if (DateUtil.isCellDateFormatted(cell)) {
            // Converted to a Date and back in the same zone, so the day cannot shift
            LocalDateTime value = LocalDateTime.ofInstant(
                    cell.getDateCellValue().toInstant(), ZoneId.systemDefault());
            if (column.equals("date")) {
                return value.toLocalTime().equals(LocalTime.MIDNIGHT) ? value.toLocalDate().toString() : null;
            }
            boolean timeOnly = cell.getNumericCellValue() < 1 && value.getSecond() == 0 && value.getNano() == 0;
            return column.endsWith("EndTime") && timeOnly
                    ? String.format(Locale.ROOT, "%02d:%02d", value.getHour(), value.getMinute())
                    : null;
        }
        // 1.0 becomes "1"; 1.5 stays "1.5" and is refused later rather than cut to 1
        return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
    }

    /** Stops a small upload that unpacks to something huge, before POI loads it. */
    private static void checkZipSize(byte[] bytes) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            byte[] buffer = new byte[8192];
            long total = 0;
            int entries = 0;
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (++entries > MAX_ZIP_ENTRIES) {
                    throw invalidFile();
                }
                for (int read = zip.read(buffer); read >= 0; read = zip.read(buffer)) {
                    total += read;
                    if (total > MAX_UNZIPPED_BYTES) {
                        throw invalidFile();
                    }
                }
            }
            if (entries == 0) {
                throw invalidFile();
            }
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Unreadable calendar workbook", e);
            throw invalidFile();
        }
    }

    /**
     * Checks every row against the rules and the stored days. Import only adds new days; a day
     * already entered is a CONFLICT row. A dry run writes nothing.
     */
    @Transactional
    public CalendarImportResult importRows(AuthService.Principal actor, ParsedFile file, boolean dryRun) {
        requireWrite(actor);
        List<RowError> errors = new ArrayList<>();
        List<CalendarEntryDto> ready = new ArrayList<>();
        Set<LocalDate> seen = new HashSet<>();
        for (FileRow row : file.rows()) {
            Map<String, String> problems = new LinkedHashMap<>();
            row.bad().forEach(field -> problems.put(field, "INVALID"));

            LocalDate date = null;
            try {
                date = CalendarEntryRules.parseDate(row.values().get("date"));
                if (!seen.add(date)) {
                    problems.putIfAbsent("date", "DUPLICATE");
                } else if (calendar.day(date.toString()).mapped()) {
                    problems.putIfAbsent("date", "CONFLICT");
                }
            } catch (ApiException e) {
                problems.putIfAbsent("date", row.values().containsKey("date") ? "INVALID" : "REQUIRED");
            }

            CalendarEntryDto raw = new CalendarEntryDto(null, true,
                    number(row, "kollamYear", problems), number(row, "kollamMonth", problems),
                    number(row, "kollamDay", problems), number(row, "star1Id", problems),
                    row.values().get("star1EndTime"), number(row, "star2Id", problems),
                    row.values().get("star2EndTime"), row.values().get("tithiEn"),
                    row.values().get("tithiMl"), row.values().get("festivalEn"),
                    row.values().get("festivalMl"), null);
            // The placeholder date is only for checking a row whose date is already an error
            CalendarEntryDto entry = CalendarEntryRules.normalize(date != null ? date : LocalDate.EPOCH, raw);
            for (CalendarEntryRules.Violation violation : CalendarEntryRules.check(entry)) {
                if (!violation.code().equals("EMPTY") || problems.isEmpty()) {
                    problems.putIfAbsent(violation.field(), violation.code());
                }
            }

            if (problems.isEmpty()) {
                ready.add(entry);
            } else {
                problems.forEach((field, code) -> errors.add(new RowError(row.number(), field, code)));
            }
        }
        CalendarImportResult result = new CalendarImportResult(dryRun, ready.size(),
                file.rows().size() - ready.size(), errors);
        if (dryRun) {
            return result;
        }
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.IMPORT_INVALID, Map.of(
                    "valid", result.valid(), "invalid", result.invalid(), "errors", errors));
        }
        calendar.saveAll(actor, ready);
        List<String> dates = ready.stream().map(CalendarEntryDto::date).sorted().toList();
        audit.record(actor, AuditLog.Action.IMPORT, AuditLog.EntityType.CALENDAR_ENTRY,
                dates.getFirst() + ".." + dates.getLast(), null,
                Map.of("rows", dates.size(), "fileName", file.fileName()), null);
        return result;
    }

    private static Integer number(FileRow row, String field, Map<String, String> problems) {
        String value = row.values().get(field);
        if (value == null) {
            return null;
        }
        if (value.matches("\\d{1,9}")) {
            return Integer.valueOf(value);
        }
        problems.putIfAbsent(field, "INVALID");
        return null;
    }

    private static ApiException invalidFile() {
        return new ApiException(ErrorCode.IMPORT_INVALID);
    }
}
