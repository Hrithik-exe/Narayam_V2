package com.narayam.calendar;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/** The contract's {@code Entry}. An unmapped day serialises as {@code {date, mapped:false}}. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CalendarEntryDto(
        @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}") String date,
        Boolean mapped,
        Integer kollamYear,
        @Min(1) @Max(12) Integer kollamMonth,
        @Min(1) @Max(32) Integer kollamDay,
        @Min(1) @Max(27) Integer star1Id,
        @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d") String star1EndTime,
        @Min(1) @Max(27) Integer star2Id,
        @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d") String star2EndTime,
        String tithiEn,
        String tithiMl,
        String festivalEn,
        String festivalMl,
        Integer version) {
}
