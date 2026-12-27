package com.narayam.calendar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.Immutable;

/** Seeded lookup row (ids 1 to 12). Read-only: the migration owns the data. */
@Entity
@Immutable
@Table(name = "kollavarsham_months")
public class KollavarshamMonth {

    @Id
    @NotNull
    @Min(1)
    @Max(12)
    private Integer id;

    @NotBlank
    @Column(name = "name_ml", nullable = false)
    private String nameMl;

    @NotBlank
    @Column(name = "name_en", nullable = false)
    private String nameEn;

    public Integer getId() {
        return id;
    }

    public String getNameMl() {
        return nameMl;
    }

    public String getNameEn() {
        return nameEn;
    }
}
