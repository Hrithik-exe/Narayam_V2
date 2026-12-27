package com.narayam.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.narayam.support.SqliteTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Limit;

class CalendarRepositoryTest extends SqliteTestBase {

    @Autowired
    private CalendarEntryRepository entries;
    @Autowired
    private NakshatraRepository nakshatras;
    @Autowired
    private KollavarshamMonthRepository months;

    private int userId;

    @BeforeEach
    void createUser() {
        userId = insertUser();
    }

    @Test
    void seededLookupsLoadInIdOrder() {
        assertThat(nakshatras.findAllByOrderByIdAsc()).hasSize(27)
                .extracting(Nakshatra::getId).isSorted();
        assertThat(months.findAllByOrderByIdAsc()).hasSize(12)
                .extracting(KollavarshamMonth::getId).isSorted();
        assertThat(nakshatras.findById(1).orElseThrow().getNameEn()).isEqualTo("Ashwathi");
        assertThat(months.findById(12).orElseThrow().getNameEn()).isEqualTo("Karkidakam");
        assertThat(nakshatras.findById(28)).isEmpty();
        assertThat(months.findById(13)).isEmpty();
    }

    @Test
    void entryRoundTripsThroughTheDatabase() {
        CalendarEntry entry = entry("2026-03-01", 1, 2);
        entry.setKollamMonth(8);
        entry.setStar1EndTime("06:30");
        entries.save(entry);
        em.flush();
        em.clear();

        CalendarEntry found = entries.findById("2026-03-01").orElseThrow();

        assertThat(found.getStar1Id()).isEqualTo(1);
        assertThat(found.getStar2Id()).isEqualTo(2);
        assertThat(found.getKollamMonth()).isEqualTo(8);
        assertThat(found.getStar1EndTime()).isEqualTo("06:30");
        assertThat(found.getUpdatedBy()).isEqualTo(userId);
        assertThat(found.getVersion()).isZero();
        assertThat(entries.findById("2026-03-02")).isEmpty();
    }

    @Test
    void rangeIsInclusiveAndLastEnteredDayIsFound() {
        assertThat(entries.findFirstByOrderByGregorianDateDesc()).isEmpty();
        entries.save(entry("2026-03-03", 3, null));
        entries.save(entry("2026-02-28", 1, null));
        entries.save(entry("2026-03-01", 2, null));
        entries.save(entry("2026-03-04", 4, null));
        em.flush();
        em.clear();

        assertThat(entries.findByGregorianDateBetweenOrderByGregorianDateAsc("2026-03-01", "2026-03-03"))
                .extracting(CalendarEntry::getGregorianDate).containsExactly("2026-03-01", "2026-03-03");
        assertThat(entries.findFirstByOrderByGregorianDateDesc().orElseThrow().getGregorianDate())
                .isEqualTo("2026-03-04");
    }

    @Test
    void nakshatraQueryMatchesEitherStarFromTheGivenDate() {
        entries.save(entry("2026-02-28", 5, null));
        entries.save(entry("2026-03-01", 4, 5));
        entries.save(entry("2026-03-02", 6, null));
        entries.save(entry("2026-03-03", 5, 6));
        em.flush();
        em.clear();

        assertThat(entries.findFromDateByNakshatra("2026-03-01", 5, Limit.of(10)))
                .extracting(CalendarEntry::getGregorianDate).containsExactly("2026-03-01", "2026-03-03");
        assertThat(entries.findFromDateByNakshatra("2026-03-01", 5, Limit.of(1)))
                .extracting(CalendarEntry::getGregorianDate).containsExactly("2026-03-01");
    }

    @Test
    void staleEntrySaveIsRejected() {
        CalendarEntry stale = entries.save(entry("2026-03-01", 1, null));
        em.flush();
        em.clear();
        entries.findById("2026-03-01").orElseThrow().setStar1Id(2);
        em.flush();
        em.clear();
        stale.setStar1Id(3);

        assertThatThrownBy(() -> entries.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(jdbc.queryForObject(
                "select star1_id from calendar_entries where gregorian_date = '2026-03-01'", Integer.class))
                .isEqualTo(2);
    }

    private CalendarEntry entry(String date, Integer star1, Integer star2) {
        CalendarEntry entry = new CalendarEntry(date);
        entry.setStar1Id(star1);
        entry.setStar2Id(star2);
        entry.setUpdatedAt("2026-01-01T00:00:00Z");
        entry.setUpdatedBy(userId);
        return entry;
    }
}
