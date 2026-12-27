package com.narayam.pooja;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.narayam.support.SqliteTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;

class PoojaRepositoryTest extends SqliteTestBase {

    @Autowired
    private DeityRepository deities;
    @Autowired
    private CategoryRepository categories;
    @Autowired
    private PoojaRepository poojas;

    @Test
    void poojaRoundTripsThroughTheDatabase() {
        Deity deity = deities.save(deity("Deity", 0, true));
        Category category = categories.save(category("Category", 0, true));
        Pooja pooja = pooja("Pooja", true);
        pooja.setDeityId(deity.getId());
        pooja.setCategoryId(category.getId());
        pooja.setPricePaise(5_000_000_000L);
        Integer id = poojas.save(pooja).getId();
        em.flush();
        em.clear();

        Pooja found = poojas.findById(id).orElseThrow();

        assertThat(found.getPricePaise()).isEqualTo(5_000_000_000L);
        assertThat(found.getDeityId()).isEqualTo(deity.getId());
        assertThat(found.getCategoryId()).isEqualTo(category.getId());
        assertThat(found.getNameMl()).isEqualTo("പൂജ");
        assertThat(found.getMaxDailyQuota()).isNull();
        assertThat(found.getVersion()).isZero();
    }

    @Test
    void deitiesAreOrderedAndFilteredByActive() {
        deities.save(deity("Second", 2, true));
        deities.save(deity("Hidden", 1, false));
        deities.save(deity("First", 0, true));
        em.flush();
        em.clear();

        assertThat(deities.findAllByOrderBySortOrderAscIdAsc())
                .extracting(Deity::getNameEn).containsExactly("First", "Hidden", "Second");
        assertThat(deities.findByActiveTrueOrderBySortOrderAscIdAsc())
                .extracting(Deity::getNameEn).containsExactly("First", "Second");
    }

    @Test
    void categoriesAreOrderedAndFilteredByActive() {
        categories.save(category("Second", 2, true));
        categories.save(category("Hidden", 1, false));
        categories.save(category("First", 0, true));
        em.flush();
        em.clear();

        assertThat(categories.findAllByOrderBySortOrderAscIdAsc())
                .extracting(Category::getNameEn).containsExactly("First", "Hidden", "Second");
        assertThat(categories.findByActiveTrueOrderBySortOrderAscIdAsc())
                .extracting(Category::getNameEn).containsExactly("First", "Second");
    }

    @Test
    void poojasAreOrderedByNameAndFilteredByActive() {
        poojas.save(pooja("C", true));
        poojas.save(pooja("B", false));
        poojas.save(pooja("A", true));
        em.flush();
        em.clear();

        assertThat(poojas.findAllByOrderByNameEnAscIdAsc())
                .extracting(Pooja::getNameEn).containsExactly("A", "B", "C");
        assertThat(poojas.findByActiveTrueOrderByNameEnAscIdAsc())
                .extracting(Pooja::getNameEn).containsExactly("A", "C");
    }

    @Test
    void stalePoojaSaveIsRejected() {
        Pooja stale = poojas.save(pooja("Original", true));
        em.flush();
        em.clear();
        Pooja current = poojas.findById(stale.getId()).orElseThrow();
        current.setNameEn("Winner");
        em.flush();
        em.clear();
        stale.setNameEn("Loser");

        assertThatThrownBy(() -> poojas.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(jdbc.queryForObject("select name_en from poojas where id = ?", String.class, stale.getId()))
                .isEqualTo("Winner");
    }

    @Test
    void staleDeitySaveIsRejected() {
        Deity stale = deities.save(deity("Original", 0, true));
        em.flush();
        em.clear();
        deities.findById(stale.getId()).orElseThrow().setNameEn("Winner");
        em.flush();
        em.clear();
        stale.setNameEn("Loser");

        assertThatThrownBy(() -> deities.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void staleCategorySaveIsRejected() {
        Category stale = categories.save(category("Original", 0, true));
        em.flush();
        em.clear();
        categories.findById(stale.getId()).orElseThrow().setNameEn("Winner");
        em.flush();
        em.clear();
        stale.setNameEn("Loser");

        assertThatThrownBy(() -> categories.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    private static Deity deity(String name, int sortOrder, boolean active) {
        Deity deity = new Deity();
        deity.setNameEn(name);
        deity.setNameMl("ദേവത");
        deity.setSortOrder(sortOrder);
        deity.setActive(active);
        return deity;
    }

    private static Category category(String name, int sortOrder, boolean active) {
        Category category = new Category();
        category.setNameEn(name);
        category.setNameMl("വിഭാഗം");
        category.setSortOrder(sortOrder);
        category.setActive(active);
        return category;
    }

    private static Pooja pooja(String name, boolean active) {
        Pooja pooja = new Pooja();
        pooja.setNameEn(name);
        pooja.setNameMl("പൂജ");
        pooja.setPricePaise(100L);
        pooja.setActive(active);
        return pooja;
    }
}
