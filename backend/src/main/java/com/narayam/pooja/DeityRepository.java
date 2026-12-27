package com.narayam.pooja;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Has no delete methods on purpose: catalog rows are only deactivated. */
public interface DeityRepository extends Repository<Deity, Integer> {

    <S extends Deity> S save(S deity);

    Optional<Deity> findById(Integer id);

    List<Deity> findAllByOrderBySortOrderAscIdAsc();

    List<Deity> findByActiveTrueOrderBySortOrderAscIdAsc();
}
