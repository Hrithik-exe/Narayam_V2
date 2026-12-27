package com.narayam.calendar;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * One user-entered calendar day. Nothing here is computed from astronomy.
 * {@code gregorianDate} is an IST yyyy-MM-dd date; {@code updatedAt} is a UTC instant.
 */
@Entity
@Table(name = "calendar_entries")
public class CalendarEntry {

    @Id
    @NotNull
    @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}")
    @Column(name = "gregorian_date", nullable = false, updatable = false)
    private String gregorianDate;

    @Column(name = "kollam_year")
    private Integer kollamYear;

    @Min(1)
    @Max(12)
    @Column(name = "kollam_month")
    private Integer kollamMonth;

    @Min(1)
    @Max(32)
    @Column(name = "kollam_day")
    private Integer kollamDay;

    @Min(1)
    @Max(27)
    @Column(name = "star1_id")
    private Integer star1Id;

    @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d")
    @Column(name = "star1_end_time")
    private String star1EndTime;

    @Min(1)
    @Max(27)
    @Column(name = "star2_id")
    private Integer star2Id;

    @Pattern(regexp = "([01]\\d|2[0-3]):[0-5]\\d")
    @Column(name = "star2_end_time")
    private String star2EndTime;

    @Column(name = "tithi_en")
    private String tithiEn;

    @Column(name = "tithi_ml")
    private String tithiMl;

    @Column(name = "festival_en")
    private String festivalEn;

    @Column(name = "festival_ml")
    private String festivalMl;

    @NotNull
    @Column(name = "updated_at", nullable = false)
    private String updatedAt;

    @NotNull
    @Column(name = "updated_by", nullable = false)
    private Integer updatedBy;

    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    protected CalendarEntry() {
    }

    public CalendarEntry(String gregorianDate) {
        this.gregorianDate = gregorianDate;
    }

    public String getGregorianDate() {
        return gregorianDate;
    }

    public Integer getKollamYear() {
        return kollamYear;
    }

    public void setKollamYear(Integer kollamYear) {
        this.kollamYear = kollamYear;
    }

    public Integer getKollamMonth() {
        return kollamMonth;
    }

    public void setKollamMonth(Integer kollamMonth) {
        this.kollamMonth = kollamMonth;
    }

    public Integer getKollamDay() {
        return kollamDay;
    }

    public void setKollamDay(Integer kollamDay) {
        this.kollamDay = kollamDay;
    }

    public Integer getStar1Id() {
        return star1Id;
    }

    public void setStar1Id(Integer star1Id) {
        this.star1Id = star1Id;
    }

    public String getStar1EndTime() {
        return star1EndTime;
    }

    public void setStar1EndTime(String star1EndTime) {
        this.star1EndTime = star1EndTime;
    }

    public Integer getStar2Id() {
        return star2Id;
    }

    public void setStar2Id(Integer star2Id) {
        this.star2Id = star2Id;
    }

    public String getStar2EndTime() {
        return star2EndTime;
    }

    public void setStar2EndTime(String star2EndTime) {
        this.star2EndTime = star2EndTime;
    }

    public String getTithiEn() {
        return tithiEn;
    }

    public void setTithiEn(String tithiEn) {
        this.tithiEn = tithiEn;
    }

    public String getTithiMl() {
        return tithiMl;
    }

    public void setTithiMl(String tithiMl) {
        this.tithiMl = tithiMl;
    }

    public String getFestivalEn() {
        return festivalEn;
    }

    public void setFestivalEn(String festivalEn) {
        this.festivalEn = festivalEn;
    }

    public String getFestivalMl() {
        return festivalMl;
    }

    public void setFestivalMl(String festivalMl) {
        this.festivalMl = festivalMl;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Integer getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Integer updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Integer getVersion() {
        return version;
    }
}
