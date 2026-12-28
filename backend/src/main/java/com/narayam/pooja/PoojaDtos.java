package com.narayam.pooja;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** API shapes of the catalog. A null flag means "default" on create and "keep" on update. */
public final class PoojaDtos {

    private PoojaDtos() {
    }

    /** Body for a deity or category. {@code version} is used by PUT only. */
    public record NameRequest(
            @NotBlank @Size(max = 200) String nameEn,
            @NotBlank @Size(max = 200) String nameMl,
            Integer sortOrder,
            Boolean active,
            Integer version) {
    }

    public record NameResponse(Integer id, String nameEn, String nameMl, Integer sortOrder,
            Boolean active, Integer version) {

        static NameResponse from(Deity d) {
            return new NameResponse(d.getId(), d.getNameEn(), d.getNameMl(), d.getSortOrder(),
                    d.getActive(), d.getVersion());
        }

        static NameResponse from(Category c) {
            return new NameResponse(c.getId(), c.getNameEn(), c.getNameMl(), c.getSortOrder(),
                    c.getActive(), c.getVersion());
        }
    }

    /**
     * {@code pricePaise} is read as an exact decimal so that 10.5 is rejected; binding it to a
     * whole-number type would silently cut off the fraction.
     */
    public record PoojaRequest(
            Integer deityId,
            Integer categoryId,
            @NotBlank @Size(max = 200) String nameEn,
            @NotBlank @Size(max = 200) String nameMl,
            @Size(max = 500) String phoneticAliases,
            @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 0) BigDecimal pricePaise,
            Boolean variableAmount,
            Boolean requiresNakshatra,
            @Positive Integer maxDailyQuota,
            Boolean printToken,
            Boolean active,
            Integer version) {
    }

    public record PoojaResponse(Integer id, Integer deityId, Integer categoryId, String nameEn,
            String nameMl, String phoneticAliases, Long pricePaise, Boolean variableAmount,
            Boolean requiresNakshatra, Integer maxDailyQuota, Boolean printToken, Boolean active,
            Integer version) {

        static PoojaResponse from(Pooja p) {
            return new PoojaResponse(p.getId(), p.getDeityId(), p.getCategoryId(), p.getNameEn(),
                    p.getNameMl(), p.getPhoneticAliases(), p.getPricePaise(), p.getVariableAmount(),
                    p.getRequiresNakshatra(), p.getMaxDailyQuota(), p.getPrintToken(), p.getActive(),
                    p.getVersion());
        }
    }
}
