package com.narayam.pooja;

import com.narayam.audit.AuditLog;
import com.narayam.audit.AuditService;
import com.narayam.auth.AuthService;
import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import com.narayam.pooja.PoojaDtos.NameRequest;
import com.narayam.pooja.PoojaDtos.NameResponse;
import com.narayam.pooja.PoojaDtos.PoojaRequest;
import com.narayam.pooja.PoojaDtos.PoojaResponse;
import jakarta.persistence.EntityManager;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Catalog rules. Every change and its audit row share one transaction. Nothing is deleted. */
@Service
public class CatalogService {

    private final DeityRepository deities;
    private final CategoryRepository categories;
    private final PoojaRepository poojas;
    private final AuditService audit;
    private final EntityManager em;

    public CatalogService(DeityRepository deities, CategoryRepository categories,
            PoojaRepository poojas, AuditService audit, EntityManager em) {
        this.deities = deities;
        this.categories = categories;
        this.poojas = poojas;
        this.audit = audit;
        this.em = em;
    }

    @Transactional
    public List<NameResponse> deities(boolean activeOnly) {
        List<Deity> rows = activeOnly
                ? deities.findByActiveTrueOrderBySortOrderAscIdAsc()
                : deities.findAllByOrderBySortOrderAscIdAsc();
        return rows.stream().map(NameResponse::from).toList();
    }

    @Transactional
    public NameResponse createDeity(AuthService.Principal actor, NameRequest request) {
        Deity deity = new Deity();
        apply(deity, request);
        deities.save(deity);
        em.flush();
        NameResponse after = NameResponse.from(deity);
        record(actor, AuditLog.Action.CREATE, AuditLog.EntityType.DEITY, after.id(), null, after);
        return after;
    }

    @Transactional
    public NameResponse updateDeity(AuthService.Principal actor, Integer id, NameRequest request) {
        Deity deity = deities.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        requireVersion(request.version(), deity.getVersion());
        NameResponse before = NameResponse.from(deity);
        apply(deity, request);
        em.flush();
        NameResponse after = NameResponse.from(deity);
        record(actor, changeOf(before.active(), after.active()), AuditLog.EntityType.DEITY, id, before, after);
        return after;
    }

    private static void apply(Deity deity, NameRequest request) {
        deity.setNameEn(clean(request.nameEn()));
        deity.setNameMl(clean(request.nameMl()));
        deity.setSortOrder(keep(request.sortOrder(), deity.getSortOrder()));
        deity.setActive(keep(request.active(), deity.getActive()));
    }

    @Transactional
    public List<NameResponse> categories(boolean activeOnly) {
        List<Category> rows = activeOnly
                ? categories.findByActiveTrueOrderBySortOrderAscIdAsc()
                : categories.findAllByOrderBySortOrderAscIdAsc();
        return rows.stream().map(NameResponse::from).toList();
    }

    @Transactional
    public NameResponse createCategory(AuthService.Principal actor, NameRequest request) {
        Category category = new Category();
        apply(category, request);
        categories.save(category);
        em.flush();
        NameResponse after = NameResponse.from(category);
        record(actor, AuditLog.Action.CREATE, AuditLog.EntityType.CATEGORY, after.id(), null, after);
        return after;
    }

    @Transactional
    public NameResponse updateCategory(AuthService.Principal actor, Integer id, NameRequest request) {
        Category category = categories.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        requireVersion(request.version(), category.getVersion());
        NameResponse before = NameResponse.from(category);
        apply(category, request);
        em.flush();
        NameResponse after = NameResponse.from(category);
        record(actor, changeOf(before.active(), after.active()), AuditLog.EntityType.CATEGORY, id, before, after);
        return after;
    }

    private static void apply(Category category, NameRequest request) {
        category.setNameEn(clean(request.nameEn()));
        category.setNameMl(clean(request.nameMl()));
        category.setSortOrder(keep(request.sortOrder(), category.getSortOrder()));
        category.setActive(keep(request.active(), category.getActive()));
    }

    @Transactional
    public List<PoojaResponse> poojas(String query, boolean activeOnly) {
        List<Pooja> rows = activeOnly
                ? poojas.findByActiveTrueOrderByNameEnAscIdAsc()
                : poojas.findAllByOrderByNameEnAscIdAsc();
        return PoojaSearch.search(rows, query, CatalogService::searchTexts).stream()
                .map(PoojaResponse::from)
                .toList();
    }

    @Transactional
    public PoojaResponse createPooja(AuthService.Principal actor, PoojaRequest request) {
        Pooja pooja = new Pooja();
        apply(pooja, request);
        poojas.save(pooja);
        em.flush();
        PoojaResponse after = PoojaResponse.from(pooja);
        record(actor, AuditLog.Action.CREATE, AuditLog.EntityType.POOJA, after.id(), null, after);
        return after;
    }

    @Transactional
    public PoojaResponse updatePooja(AuthService.Principal actor, Integer id, PoojaRequest request) {
        Pooja pooja = poojas.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        requireVersion(request.version(), pooja.getVersion());
        PoojaResponse before = PoojaResponse.from(pooja);
        apply(pooja, request);
        em.flush();
        PoojaResponse after = PoojaResponse.from(pooja);
        record(actor, changeOf(before.active(), after.active()), AuditLog.EntityType.POOJA, id, before, after);
        return after;
    }

    private void apply(Pooja pooja, PoojaRequest request) {
        // Checked before any setter, so a bad id never reaches the database
        if (request.deityId() != null && deities.findById(request.deityId()).isEmpty()
                || request.categoryId() != null && categories.findById(request.categoryId()).isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        pooja.setDeityId(request.deityId());
        pooja.setCategoryId(request.categoryId());
        pooja.setNameEn(clean(request.nameEn()));
        pooja.setNameMl(clean(request.nameMl()));
        String aliases = request.phoneticAliases();
        pooja.setPhoneticAliases(aliases == null || aliases.isBlank() ? null : clean(aliases));
        pooja.setPricePaise(request.pricePaise().longValueExact());
        pooja.setVariableAmount(keep(request.variableAmount(), pooja.getVariableAmount()));
        pooja.setRequiresNakshatra(keep(request.requiresNakshatra(), pooja.getRequiresNakshatra()));
        pooja.setMaxDailyQuota(request.maxDailyQuota());
        pooja.setPrintToken(keep(request.printToken(), pooja.getPrintToken()));
        pooja.setActive(keep(request.active(), pooja.getActive()));
    }

    private static List<String> searchTexts(Pooja pooja) {
        List<String> texts = new ArrayList<>();
        texts.add(pooja.getNameEn());
        texts.add(pooja.getNameMl());
        if (pooja.getPhoneticAliases() != null) {
            texts.addAll(List.of(pooja.getPhoneticAliases().split(",")));
        }
        return texts;
    }

    /** A missing or old version is a stale write (409). */
    private static void requireVersion(Integer sent, Integer stored) {
        if (!Objects.equals(sent, stored)) {
            throw new ApiException(ErrorCode.CONFLICT);
        }
    }

    private static <T> T keep(T sent, T current) {
        return sent != null ? sent : current;
    }

    private static String clean(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFC).strip();
    }

    private static AuditLog.Action changeOf(Boolean wasActive, Boolean isActive) {
        return wasActive && !isActive ? AuditLog.Action.DEACTIVATE : AuditLog.Action.UPDATE;
    }

    private void record(AuthService.Principal actor, AuditLog.Action action, AuditLog.EntityType type,
            Integer id, Object before, Object after) {
        audit.record(actor, action, type, String.valueOf(id), before, after, null);
    }
}
