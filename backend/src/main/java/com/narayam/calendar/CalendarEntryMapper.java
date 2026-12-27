package com.narayam.calendar;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Converts between calendar rows and the API shape. */
public final class CalendarEntryMapper {

    private CalendarEntryMapper() {
    }

    public static CalendarEntryDto unmapped(LocalDate date) {
        return new CalendarEntryDto(date.toString(), false,
                null, null, null, null, null, null, null, null, null, null, null, null);
    }

    public static CalendarEntryDto toDto(CalendarEntry e) {
        return new CalendarEntryDto(e.getGregorianDate(), true,
                e.getKollamYear(),
                e.getKollamMonth(),
                e.getKollamDay(),
                e.getStar1Id(),
                e.getStar1EndTime(),
                e.getStar2Id(),
                e.getStar2EndTime(),
                e.getTithiEn(),
                e.getTithiMl(),
                e.getFestivalEn(),
                e.getFestivalMl(),
                e.getVersion());
    }

    /**
     * Copies the editable fields. The date stays the row's own, and the caller must
     * compare {@code version} before saving (stale writes are CONFLICT).
     */
    public static void apply(CalendarEntryDto dto, CalendarEntry target, Instant now, Integer userId) {
        target.setKollamYear(dto.kollamYear());
        target.setKollamMonth(dto.kollamMonth());
        target.setKollamDay(dto.kollamDay());
        target.setStar1Id(dto.star1Id());
        target.setStar1EndTime(dto.star1EndTime());
        target.setStar2Id(dto.star2Id());
        target.setStar2EndTime(dto.star2EndTime());
        target.setTithiEn(dto.tithiEn());
        target.setTithiMl(dto.tithiMl());
        target.setFestivalEn(dto.festivalEn());
        target.setFestivalMl(dto.festivalMl());
        target.setUpdatedAt(now.truncatedTo(ChronoUnit.SECONDS).toString());
        target.setUpdatedBy(userId);
    }
}
