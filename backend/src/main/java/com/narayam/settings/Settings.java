package com.narayam.settings;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/** The single settings row (id = 1), created by the setup wizard. */
@Entity
@Table(name = "settings")
public class Settings {

    public static final int ID = 1;
    public static final int DEFAULT_PRINTER_PORT = 9100;

    public enum PrintMode {
        THERMAL_58, THERMAL_80, A5, A4, PREPRINTED
    }

    @Id
    private Integer id;

    private String templeNameEn;
    private String templeNameMl;
    private String addressEn;
    private String addressMl;
    private String phone;
    private byte[] logo;
    private String logoContentType;
    private String receiptPrefix;
    private int fyStartMonth;
    private String upiId;
    private String upiPayeeName;

    @Enumerated(EnumType.STRING)
    private PrintMode printMode;

    private boolean allowStaffCalendarEntry;
    private String backupSecondaryDir;
    private boolean autoBackupOnExit;
    private String printerHost;
    private String printerName;
    private int printerPort;
    private Instant updatedAt;

    @Version
    private Integer version;

    protected Settings() {
    }

    public static Settings initial(String templeNameEn, String templeNameMl, String addressEn,
            String addressMl, String phone, Instant now) {
        Settings s = new Settings();
        s.id = ID;
        s.templeNameEn = templeNameEn;
        s.templeNameMl = templeNameMl;
        s.addressEn = addressEn;
        s.addressMl = addressMl;
        s.phone = phone;
        s.receiptPrefix = "NR";
        s.fyStartMonth = 4;
        s.printMode = PrintMode.A5;
        s.printerPort = DEFAULT_PRINTER_PORT;
        s.updatedAt = now;
        return s;
    }

    public String getTempleNameEn() {
        return templeNameEn;
    }

    public String getTempleNameMl() {
        return templeNameMl;
    }

    public byte[] getLogo() {
        return logo;
    }

    public String getPrinterHost() {
        return printerHost;
    }

    public String getPrinterName() {
        return printerName;
    }

    public int getPrinterPort() {
        return printerPort;
    }

    public String getReceiptPrefix() {
        return receiptPrefix;
    }

    public int getFyStartMonth() {
        return fyStartMonth;
    }

    public String getUpiId() {
        return upiId;
    }

    public boolean isAllowStaffCalendarEntry() {
        return allowStaffCalendarEntry;
    }
}
