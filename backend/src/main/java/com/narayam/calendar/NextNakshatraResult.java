package com.narayam.calendar;

/**
 * Next entered date of a nakshatra, with warnings the UI must show.
 *
 * @param date                   yyyy-MM-dd, or null when no entered day matches
 * @param unmappedHorizonReached true when the entered calendar ran out without a match
 * @param hasUnmappedGap         true when days without a star lie before the match (or before the horizon)
 * @param unmappedDaysBefore     how many such days, counted from fromDate
 * @param nextDayMissing         true when the match is only a second star and the following day has no
 *                               star entered, so the date is provisional
 */
public record NextNakshatraResult(
        Integer nakshatraId,
        String fromDate,
        String date,
        boolean unmappedHorizonReached,
        boolean hasUnmappedGap,
        int unmappedDaysBefore,
        boolean nextDayMissing) {
}
