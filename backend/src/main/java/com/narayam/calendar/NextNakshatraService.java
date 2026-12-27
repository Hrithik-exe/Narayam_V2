package com.narayam.calendar;

import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Finds nakshatra dates from user-entered rows only. No astronomy is computed. */
@Service
public class NextNakshatraService {

    /** Days read before fromDate, so a run that started earlier is not reported twice. */
    private static final int LOOK_BACK_DAYS = 3;

    private final CalendarEntryRepository entries;

    public NextNakshatraService(CalendarEntryRepository entries) {
        this.entries = entries;
    }

    @Transactional
    public NextNakshatraResult findNext(Integer nakshatraId, LocalDate fromDate) {
        if (nakshatraId == null || nakshatraId < 1 || nakshatraId > 27 || fromDate == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        LocalDate horizon = entries.findFirstByOrderByGregorianDateDesc()
                .map(e -> LocalDate.parse(e.getGregorianDate()))
                .orElse(null);
        if (horizon == null || horizon.isBefore(fromDate)) {
            return new NextNakshatraResult(nakshatraId, fromDate.toString(), null, true, false, 0, false);
        }
        List<CalendarEntry> rows = entries.findByGregorianDateBetweenOrderByGregorianDateAsc(
                fromDate.minusDays(LOOK_BACK_DAYS).toString(), horizon.toString());
        return search(rows, nakshatraId, fromDate, horizon);
    }

    /** rows must be in date order and end at the horizon. */
    static NextNakshatraResult search(List<CalendarEntry> rows, Integer nakshatraId,
            LocalDate fromDate, LocalDate horizon) {
        Map<LocalDate, CalendarEntry> byDate = rows.stream().collect(Collectors.toMap(
                e -> LocalDate.parse(e.getGregorianDate()), Function.identity()));
        LocalDate match = null;
        List<CalendarEntry> run = new ArrayList<>();
        for (LocalDate day = fromDate.minusDays(LOOK_BACK_DAYS);
                match == null && !day.isAfter(horizon.plusDays(1)); day = day.plusDays(1)) {
            CalendarEntry entry = byDate.get(day);
            if (entry != null && carries(entry, nakshatraId)) {
                run.add(entry);
            } else if (!run.isEmpty()) {
                LocalDate chosen = pickDay(run, nakshatraId);
                if (!chosen.isBefore(fromDate)) {
                    match = chosen;
                }
                run.clear();
            }
        }

        LocalDate end = match != null ? match : horizon.plusDays(1);
        int gaps = (int) fromDate.datesUntil(end).filter(d -> !hasStar(byDate.get(d))).count();
        boolean nextDayMissing = match != null
                && !Objects.equals(byDate.get(match).getStar1Id(), nakshatraId)
                && !hasStar(byDate.get(match.plusDays(1)));
        return new NextNakshatraResult(nakshatraId, fromDate.toString(),
                match == null ? null : match.toString(), match == null, gaps > 0, gaps, nextDayMissing);
    }

    /**
     * Tie-breaker for consecutive days with the same star; change only here.
     * PROVISIONAL, confirm with the temple priest: the last day that has it as
     * first (morning) star wins, else the first day of the run.
     */
    private static LocalDate pickDay(List<CalendarEntry> run, Integer nakshatraId) {
        CalendarEntry chosen = run.getFirst();
        for (CalendarEntry entry : run) {
            if (Objects.equals(entry.getStar1Id(), nakshatraId)) {
                chosen = entry;
            }
        }
        return LocalDate.parse(chosen.getGregorianDate());
    }

    private static boolean carries(CalendarEntry entry, Integer nakshatraId) {
        return Objects.equals(entry.getStar1Id(), nakshatraId)
                || Objects.equals(entry.getStar2Id(), nakshatraId);
    }

    private static boolean hasStar(CalendarEntry entry) {
        return entry != null && entry.getStar1Id() != null;
    }
}
