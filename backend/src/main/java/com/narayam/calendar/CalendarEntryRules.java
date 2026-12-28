package com.narayam.calendar;

import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Checks on typed calendar values, shared by the API and the import. Nothing is calculated. */
public final class CalendarEntryRules {

    /** About ten years; the most days one request may read or write. */
    public static final int MAX_DAYS = 3660;

    private static final int MAX_TEXT = 200;
    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern TIME = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");

    public record Violation(String field, String code) {
    }

    private CalendarEntryRules() {
    }

    public static LocalDate parseDate(String value) {
        if (value != null && DATE.matcher(value).matches()) {
            try {
                return LocalDate.parse(value);
            } catch (DateTimeException e) {
                throw invalid("date");
            }
        }
        throw invalid("date");
    }

    public static void requireRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to) || ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw invalid("to");
        }
    }

    /** Sets the date and turns blank text into null. */
    public static CalendarEntryDto normalize(LocalDate date, CalendarEntryDto d) {
        return new CalendarEntryDto(date.toString(), true, d.kollamYear(), d.kollamMonth(), d.kollamDay(),
                d.star1Id(), clean(d.star1EndTime()), d.star2Id(), clean(d.star2EndTime()),
                clean(d.tithiEn()), clean(d.tithiMl()), clean(d.festivalEn()), clean(d.festivalMl()),
                d.version());
    }

    /** Every problem in a normalized entry; an empty list means it may be saved. */
    public static List<Violation> check(CalendarEntryDto d) {
        List<Violation> found = new ArrayList<>();
        if (Stream.of(d.kollamYear(), d.kollamMonth(), d.kollamDay(), d.star1Id(), d.star1EndTime(),
                d.star2Id(), d.star2EndTime(), d.tithiEn(), d.tithiMl(), d.festivalEn(), d.festivalMl())
                .allMatch(Objects::isNull)) {
            found.add(new Violation("date", "EMPTY"));
        }
        if (d.kollamYear() != null || d.kollamMonth() != null || d.kollamDay() != null) {
            required(found, "kollamYear", d.kollamYear());
            required(found, "kollamMonth", d.kollamMonth());
            required(found, "kollamDay", d.kollamDay());
        }
        range(found, "kollamYear", d.kollamYear(), 9999);
        range(found, "kollamMonth", d.kollamMonth(), 12);
        range(found, "kollamDay", d.kollamDay(), 32);
        range(found, "star1Id", d.star1Id(), 27);
        range(found, "star2Id", d.star2Id(), 27);
        if (d.star2Id() != null) {
            required(found, "star1Id", d.star1Id());
            if (d.star2Id().equals(d.star1Id())) {
                found.add(new Violation("star2Id", "INVALID"));
            }
        }
        time(found, "star1EndTime", d.star1EndTime(), "star1Id", d.star1Id());
        time(found, "star2EndTime", d.star2EndTime(), "star2Id", d.star2Id());
        text(found, "tithiEn", d.tithiEn());
        text(found, "tithiMl", d.tithiMl());
        text(found, "festivalEn", d.festivalEn());
        text(found, "festivalMl", d.festivalMl());
        return found;
    }

    /** Throws for the first problem, naming the date and field. */
    public static void require(CalendarEntryDto d) {
        List<Violation> found = check(d);
        if (!found.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    Map.of("date", d.date(), "field", found.getFirst().field()));
        }
    }

    private static ApiException invalid(String field) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, Map.of("field", field));
    }

    private static String clean(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return Normalizer.normalize(value, Normalizer.Form.NFC).strip();
    }

    private static void required(List<Violation> found, String field, Object value) {
        if (value == null) {
            found.add(new Violation(field, "REQUIRED"));
        }
    }

    private static void range(List<Violation> found, String field, Integer value, int max) {
        if (value != null && (value < 1 || value > max)) {
            found.add(new Violation(field, "INVALID"));
        }
    }

    private static void time(List<Violation> found, String field, String value,
            String starField, Integer star) {
        if (value == null) {
            return;
        }
        if (!TIME.matcher(value).matches()) {
            found.add(new Violation(field, "INVALID"));
        }
        required(found, starField, star);
    }

    private static void text(List<Violation> found, String field, String value) {
        if (value != null && value.length() > MAX_TEXT) {
            found.add(new Violation(field, "INVALID"));
        }
    }
}
