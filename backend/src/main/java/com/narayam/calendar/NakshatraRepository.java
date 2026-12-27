package com.narayam.calendar;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Read-only: no save or delete methods on purpose. */
public interface NakshatraRepository extends Repository<Nakshatra, Integer> {

    Optional<Nakshatra> findById(Integer id);

    List<Nakshatra> findAllByOrderByIdAsc();
}
