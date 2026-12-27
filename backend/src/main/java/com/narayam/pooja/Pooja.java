package com.narayam.pooja;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** A pooja in the catalog. Money is integer paise. Deactivated, never deleted. */
@Entity
@Table(name = "poojas")
public class Pooja {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "deity_id")
    private Integer deityId;

    @Column(name = "category_id")
    private Integer categoryId;

    @NotBlank
    @Column(name = "name_en", nullable = false)
    private String nameEn;

    @NotBlank
    @Column(name = "name_ml", nullable = false)
    private String nameMl;

    @Column(name = "phonetic_aliases")
    private String phoneticAliases;

    @NotNull
    @PositiveOrZero
    @Column(name = "price_paise", nullable = false)
    private Long pricePaise;

    @NotNull
    @Column(name = "variable_amount", nullable = false)
    private Boolean variableAmount = false;

    @NotNull
    @Column(name = "requires_nakshatra", nullable = false)
    private Boolean requiresNakshatra = false;

    @Positive
    @Column(name = "max_daily_quota")
    private Integer maxDailyQuota;

    @NotNull
    @Column(name = "print_token", nullable = false)
    private Boolean printToken = false;

    @NotNull
    @Column(name = "active", nullable = false)
    private Boolean active = true;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    public Integer getId() {
        return id;
    }

    public Integer getDeityId() {
        return deityId;
    }

    public void setDeityId(Integer deityId) {
        this.deityId = deityId;
    }

    public Integer getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Integer categoryId) {
        this.categoryId = categoryId;
    }

    public String getNameEn() {
        return nameEn;
    }

    public void setNameEn(String nameEn) {
        this.nameEn = nameEn;
    }

    public String getNameMl() {
        return nameMl;
    }

    public void setNameMl(String nameMl) {
        this.nameMl = nameMl;
    }

    public String getPhoneticAliases() {
        return phoneticAliases;
    }

    public void setPhoneticAliases(String phoneticAliases) {
        this.phoneticAliases = phoneticAliases;
    }

    public Long getPricePaise() {
        return pricePaise;
    }

    public void setPricePaise(Long pricePaise) {
        this.pricePaise = pricePaise;
    }

    public Boolean getVariableAmount() {
        return variableAmount;
    }

    public void setVariableAmount(Boolean variableAmount) {
        this.variableAmount = variableAmount;
    }

    public Boolean getRequiresNakshatra() {
        return requiresNakshatra;
    }

    public void setRequiresNakshatra(Boolean requiresNakshatra) {
        this.requiresNakshatra = requiresNakshatra;
    }

    public Integer getMaxDailyQuota() {
        return maxDailyQuota;
    }

    public void setMaxDailyQuota(Integer maxDailyQuota) {
        this.maxDailyQuota = maxDailyQuota;
    }

    public Boolean getPrintToken() {
        return printToken;
    }

    public void setPrintToken(Boolean printToken) {
        this.printToken = printToken;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }

    public Integer getVersion() {
        return version;
    }
}
