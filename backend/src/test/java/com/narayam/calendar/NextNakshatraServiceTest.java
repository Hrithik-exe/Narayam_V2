package com.narayam.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import com.narayam.support.SqliteTestBase;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

class NextNakshatraServiceTest extends SqliteTestBase {

    private static final int STAR = 5;
    private static final LocalDate DAY1 = LocalDate.of(2026, 3, 1);
    private static final LocalDate DAY2 = DAY1.plusDays(1);
    private static final LocalDate DAY3 = DAY1.plusDays(2);
    private static final LocalDate DAY4 = DAY1.plusDays(3);

    @Autowired
    private NextNakshatraService service;
    @Autowired
    private CalendarEntryRepository entries;

    private int userId;

    @BeforeEach
    void createUser() {
        userId = insertUser();
    }

    @Test
    void secondStarThenFirstStarCountsOnceOnDayTwo() {
        save(DAY1, 4, STAR);
        save(DAY2, STAR, 6);
        save(DAY3, 6, null);

        assertThat(service.findNext(STAR, DAY1).date()).isEqualTo(DAY2.toString());
        assertThat(service.findNext(STAR, DAY2).date()).isEqualTo(DAY2.toString());
        assertThat(service.findNext(STAR, DAY3).date()).isNull();
    }

    @Test
    void consecutiveFirstStarDaysCountOnceOnDayTwo() {
        save(DAY1, STAR, null);
        save(DAY2, STAR, 6);
        save(DAY3, 6, null);

        assertThat(service.findNext(STAR, DAY1).date()).isEqualTo(DAY2.toString());
        assertThat(service.findNext(STAR, DAY3).date()).isNull();
    }

    @Test
    void secondStarOnlyUsesThatDay() {
        save(DAY1, 4, STAR);
        save(DAY2, 6, null);

        NextNakshatraResult result = service.findNext(STAR, DAY1);

        assertThat(result.date()).isEqualTo(DAY1.toString());
        assertThat(result.nextDayMissing()).isFalse();
        assertThat(result.unmappedHorizonReached()).isFalse();
    }

    @Test
    void secondStarBeforeAnUnenteredDayIsProvisional() {
        save(DAY1, 4, STAR);

        assertProvisionalDayOne();
    }

    @Test
    void secondStarBeforeARowWithoutStarsIsProvisional() {
        save(DAY1, 4, STAR);
        save(DAY2, null, null);

        assertProvisionalDayOne();
    }

    @Test
    void blankDaysBeforeTheMatchAreCounted() {
        save(DAY1, 4, null);
        save(DAY3, null, null);
        save(DAY4, STAR, null);

        NextNakshatraResult result = service.findNext(STAR, DAY1);

        assertThat(result.date()).isEqualTo(DAY4.toString());
        assertThat(result.hasUnmappedGap()).isTrue();
        assertThat(result.unmappedDaysBefore()).isEqualTo(2);
        assertThat(result.unmappedHorizonReached()).isFalse();
    }

    @Test
    void runningOutOfEntriesReportsTheHorizon() {
        save(DAY1, 4, null);
        save(DAY3, 6, null);

        NextNakshatraResult result = service.findNext(STAR, DAY1);

        assertThat(result.date()).isNull();
        assertThat(result.unmappedHorizonReached()).isTrue();
        assertThat(result.unmappedDaysBefore()).isEqualTo(1);
    }

    @Test
    void emptyOrEarlierCalendarReportsTheHorizon() {
        assertThat(service.findNext(STAR, DAY1).unmappedHorizonReached()).isTrue();
        save(DAY1, STAR, null);

        NextNakshatraResult result = service.findNext(STAR, DAY2);

        assertThat(result.date()).isNull();
        assertThat(result.unmappedHorizonReached()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 27})
    void boundaryNakshatraIdsAreAccepted(int id) {
        save(DAY1, id, null);

        assertThat(service.findNext(id, DAY1).date()).isEqualTo(DAY1.toString());
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 28})
    void outOfRangeNakshatraIdsAreRejected(int id) {
        assertThatThrownBy(() -> service.findNext(id, DAY1))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    private void assertProvisionalDayOne() {
        NextNakshatraResult result = service.findNext(STAR, DAY1);

        assertThat(result.date()).isEqualTo(DAY1.toString());
        assertThat(result.nextDayMissing()).isTrue();
        assertThat(result.hasUnmappedGap()).isFalse();
    }

    private void save(LocalDate date, Integer star1, Integer star2) {
        CalendarEntry entry = new CalendarEntry(date.toString());
        entry.setStar1Id(star1);
        entry.setStar2Id(star2);
        entry.setUpdatedAt("2026-01-01T00:00:00Z");
        entry.setUpdatedBy(userId);
        entries.save(entry);
    }
}
