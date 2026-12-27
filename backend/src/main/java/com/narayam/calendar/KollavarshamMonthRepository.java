package com.narayam.calendar;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Read-only: no save or delete methods on purpose. */
public interface KollavarshamMonthRepository extends Repository<KollavarshamMonth, Integer> {

    Optional<KollavarshamMonth> findById(Integer id);

    List<KollavarshamMonth> findAllByOrderByIdAsc();
}
