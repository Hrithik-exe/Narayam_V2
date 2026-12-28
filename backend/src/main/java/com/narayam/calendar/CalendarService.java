package com.narayam.calendar;

import com.narayam.audit.AuditLog;
import com.narayam.audit.AuditService;
import com.narayam.auth.AuthService;
import com.narayam.auth.Role;
import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import com.narayam.settings.Settings;
import com.narayam.settings.SettingsRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and writes entered days. Each change and its audit row share one transaction. */
@Service
public class CalendarService {

    private final CalendarEntryRepository entries;
    private final SettingsRepository settings;
    private final AuditService audit;
    private final EntityManager em;

    public CalendarService(CalendarEntryRepository entries, SettingsRepository settings,
            AuditService audit, EntityManager em) {
        this.entries = entries;
        this.settings = settings;
        this.audit = audit;
        this.em = em;
    }

    @Transactional
    public CalendarEntryDto day(String date) {
        LocalDate day = CalendarEntryRules.parseDate(date);
        return entries.findById(day.toString())
                .map(CalendarEntryMapper::toDto)
                .orElseGet(() -> CalendarEntryMapper.unmapped(day));
    }

    /** One item per day, including the days nobody has entered. */
    @Transactional
    public List<CalendarEntryDto> range(String from, String to) {
        LocalDate first = CalendarEntryRules.parseDate(from);
        LocalDate last = CalendarEntryRules.parseDate(to);
        CalendarEntryRules.requireRange(first, last);
        Map<String, CalendarEntry> entered = entries
                .findByGregorianDateBetweenOrderByGregorianDateAsc(first.toString(), last.toString())
                .stream()
                .collect(Collectors.toMap(CalendarEntry::getGregorianDate, Function.identity()));
        return first.datesUntil(last.plusDays(1))
                .map(day -> entered.containsKey(day.toString())
                        ? CalendarEntryMapper.toDto(entered.get(day.toString()))
                        : CalendarEntryMapper.unmapped(day))
                .toList();
    }

    @Transactional
    public CalendarEntryDto save(AuthService.Principal actor, String date, CalendarEntryDto body) {
        requireWrite(actor);
        LocalDate day = CalendarEntryRules.parseDate(date);
        if (body.date() != null && !body.date().equals(day.toString())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, Map.of("field", "date"));
        }
        return write(actor, check(day, body));
    }

    /** Checks every row and version first, so nothing is written unless all rows pass. */
    @Transactional
    public int saveAll(AuthService.Principal actor, List<CalendarEntryDto> bodies) {
        requireWrite(actor);
        Set<String> seen = new HashSet<>();
        List<CalendarEntryDto> ready = new ArrayList<>();
        for (CalendarEntryDto body : bodies) {
            LocalDate day = CalendarEntryRules.parseDate(body.date());
            if (!seen.add(day.toString())) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        Map.of("date", day.toString(), "field", "date"));
            }
            ready.add(check(day, body));
        }
        ready.forEach(entry -> write(actor, entry));
        return ready.size();
    }

    @Transactional
    public void delete(AuthService.Principal actor, String date) {
        requireWrite(actor);
        LocalDate day = CalendarEntryRules.parseDate(date);
        CalendarEntry entry = entries.findById(day.toString())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        CalendarEntryDto before = CalendarEntryMapper.toDto(entry);
        entries.delete(entry);
        em.flush();
        audit.record(actor, AuditLog.Action.DELETE, AuditLog.EntityType.CALENDAR_ENTRY,
                day.toString(), before, null, null);
    }

    private CalendarEntryDto check(LocalDate day, CalendarEntryDto body) {
        CalendarEntryDto clean = CalendarEntryRules.normalize(day, body);
        CalendarEntryRules.require(clean);
        // A new day has no version; an existing one must send the version it was read with
        Integer stored = entries.findById(clean.date()).map(CalendarEntry::getVersion).orElse(null);
        if (!Objects.equals(stored, clean.version())) {
            throw new ApiException(ErrorCode.CONFLICT, Map.of("date", clean.date()));
        }
        return clean;
    }

    private CalendarEntryDto write(AuthService.Principal actor, CalendarEntryDto body) {
        CalendarEntry existing = entries.findById(body.date()).orElse(null);
        CalendarEntry entry = existing != null ? existing : new CalendarEntry(body.date());
        CalendarEntryDto before = existing != null ? CalendarEntryMapper.toDto(existing) : null;
        CalendarEntryMapper.apply(body, entry, Instant.now(), actor.id());
        if (existing == null) {
            entries.save(entry);
        }
        // Flush so the reply carries the new version
        em.flush();
        CalendarEntryDto after = CalendarEntryMapper.toDto(entry);
        audit.record(actor, existing == null ? AuditLog.Action.CREATE : AuditLog.Action.UPDATE,
                AuditLog.EntityType.CALENDAR_ENTRY, body.date(), before, after, null);
        return after;
    }

    /** ADMIN always; counter staff only while the temple's setting allows it. */
    private void requireWrite(AuthService.Principal actor) {
        boolean allowed = actor.role() == Role.ADMIN
                || actor.role() == Role.COUNTER_STAFF && settings.findById(Settings.ID)
                        .map(Settings::isAllowStaffCalendarEntry)
                        .orElse(false);
        if (!allowed) {
            throw new ApiException(ErrorCode.FORBIDDEN);
        }
    }
}
