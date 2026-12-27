package com.narayam.pooja;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Has no delete methods on purpose: poojas are only deactivated. */
public interface PoojaRepository extends Repository<Pooja, Integer> {

    <S extends Pooja> S save(S pooja);

    Optional<Pooja> findById(Integer id);

    List<Pooja> findAllByOrderByNameEnAscIdAsc();

    List<Pooja> findByActiveTrueOrderByNameEnAscIdAsc();
}
