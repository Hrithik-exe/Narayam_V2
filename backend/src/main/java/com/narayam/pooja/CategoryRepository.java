package com.narayam.pooja;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Has no delete methods on purpose: catalog rows are only deactivated. */
public interface CategoryRepository extends Repository<Category, Integer> {

    <S extends Category> S save(S category);

    Optional<Category> findById(Integer id);

    List<Category> findAllByOrderBySortOrderAscIdAsc();

    List<Category> findByActiveTrueOrderBySortOrderAscIdAsc();
}
