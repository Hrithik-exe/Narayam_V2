package com.narayam.calendar;

import com.narayam.auth.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Every logged-in role may read. Writes need ADMIN, or COUNTER_STAFF when the setting allows.
 * Fixed paths such as /bulk take precedence over /{date}.
 */
@RestController
@RequestMapping("/api/calendar")
public class CalendarController {

    record NameView(Integer id, String nameMl, String nameEn) {
    }

    record BulkRequest(
            @NotNull @Size(max = CalendarEntryRules.MAX_DAYS)
            List<@NotNull @Valid CalendarEntryDto> entries) {
    }

    record BulkResult(Integer saved) {
    }

    private final CalendarService calendar;
    private final NakshatraRepository nakshatras;
    private final KollavarshamMonthRepository months;

    public CalendarController(CalendarService calendar, NakshatraRepository nakshatras,
            KollavarshamMonthRepository months) {
        this.calendar = calendar;
        this.nakshatras = nakshatras;
        this.months = months;
    }

    @GetMapping("/nakshatras")
    List<NameView> nakshatras() {
        return nakshatras.findAllByOrderByIdAsc().stream()
                .map(n -> new NameView(n.getId(), n.getNameMl(), n.getNameEn()))
                .toList();
    }

    @GetMapping("/months")
    List<NameView> months() {
        return months.findAllByOrderByIdAsc().stream()
                .map(m -> new NameView(m.getId(), m.getNameMl(), m.getNameEn()))
                .toList();
    }

    @GetMapping
    List<CalendarEntryDto> range(@RequestParam("from") String from, @RequestParam("to") String to) {
        return calendar.range(from, to);
    }

    @GetMapping("/{date}")
    CalendarEntryDto day(@PathVariable("date") String date) {
        return calendar.day(date);
    }

    @PutMapping("/bulk")
    @PreAuthorize("hasAnyRole('ADMIN','COUNTER_STAFF')")
    BulkResult bulk(@AuthenticationPrincipal AuthService.Principal actor,
            @Valid @RequestBody BulkRequest body) {
        return new BulkResult(calendar.saveAll(actor, body.entries()));
    }

    @PutMapping("/{date}")
    @PreAuthorize("hasAnyRole('ADMIN','COUNTER_STAFF')")
    CalendarEntryDto save(@AuthenticationPrincipal AuthService.Principal actor,
            @PathVariable("date") String date, @Valid @RequestBody CalendarEntryDto body) {
        return calendar.save(actor, date, body);
    }

    @DeleteMapping("/{date}")
    @PreAuthorize("hasAnyRole('ADMIN','COUNTER_STAFF')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal AuthService.Principal actor, @PathVariable("date") String date) {
        calendar.delete(actor, date);
    }
}
