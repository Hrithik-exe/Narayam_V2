package com.narayam.calendar;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Entered days only. Dates are yyyy-MM-dd text, so text order is date order. */
public interface CalendarEntryRepository extends Repository<CalendarEntry, String> {

    <S extends CalendarEntry> S save(S entry);

    /** Makes the day unmapped again. */
    void delete(CalendarEntry entry);

    Optional<CalendarEntry> findById(String gregorianDate);

    List<CalendarEntry> findByGregorianDateBetweenOrderByGregorianDateAsc(String from, String to);

    /** The last entered day, which marks how far the calendar has been filled. */
    Optional<CalendarEntry> findFirstByOrderByGregorianDateDesc();

    /** Entered days on or after {@code fromDate} with the nakshatra as first or second star. */
    @Query("""
            select e from CalendarEntry e
            where e.gregorianDate >= :fromDate
              and (e.star1Id = :nakshatraId or e.star2Id = :nakshatraId)
            order by e.gregorianDate asc
            """)
    List<CalendarEntry> findFromDateByNakshatra(@Param("fromDate") String fromDate,
            @Param("nakshatraId") Integer nakshatraId, Limit limit);
}
