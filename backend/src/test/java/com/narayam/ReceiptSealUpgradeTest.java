package com.narayam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A database with receipts made under V2 is upgraded to the current schema. */
class ReceiptSealUpgradeTest {

    @TempDir
    Path dir;

    @Test
    void oldReceiptsSurviveTheUpgradeAndAreSealed() throws SQLException {
        String url = "jdbc:sqlite:" + dir.resolve("upgrade.db") + "?foreign_keys=true&busy_timeout=5000";
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration")
                .target("2").load().migrate();

        List<String> before;
        try (Connection db = open(url)) {
            assertThat(rows(db, "select name from sqlite_master where name = 'receipt_open'")).isEmpty();
            run(db, "insert into users (id, username, password_hash, display_name, role, created_at, "
                    + "updated_at) values (1, 'test-user', 'not-a-real-hash', 'Test', 'ADMIN', "
                    + "'2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z')");
            run(db, "insert into categories (id, name_en, name_ml) values (1, 'Category', 'വിഭാഗം')");
            run(db, "insert into poojas (id, category_id, name_en, name_ml, price_paise) "
                    + "values (1, 1, 'Pooja', 'പൂജ', 100)");
            oldReceipt(db, 1);
            oldReceipt(db, 2);
            run(db, "update receipts set cancelled_at = '2026-04-02T00:00:00Z', cancelled_by = 1, "
                    + "cancel_reason = 'mistake' where id = 2");
            before = snapshot(db);
        }

        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration").load().migrate();

        try (Connection db = open(url)) {
            assertThat(rows(db, "select version from flyway_schema_history where success = 1 "
                    + "order by installed_rank")).startsWith("1|", "2|", "3|");
            assertThat(snapshot(db)).isEqualTo(before);
            assertThat(rows(db, "select receipt_id from receipt_open")).isEmpty();
            for (int id = 1; id <= 2; id++) {
                String newLine = line(id, 2);
                String reopen = "insert into receipt_open (receipt_id) values (" + id + ")";
                assertThatThrownBy(() -> run(db, newLine)).hasMessageContaining("RECEIPT_SEALED");
                assertThatThrownBy(() -> run(db, reopen)).hasMessageContaining("RECEIPT_SEALED");
            }
            assertThat(snapshot(db)).isEqualTo(before);
        }
    }

    private static Connection open(String url) throws SQLException {
        Connection db = DriverManager.getConnection(url);
        try {
            run(db, "PRAGMA foreign_keys = ON");
            assertThat(rows(db, "PRAGMA foreign_keys")).containsExactly("1|");
            return db;
        } catch (SQLException | AssertionError e) {
            db.close();
            throw e;
        }
    }

    private static void oldReceipt(Connection db, int id) throws SQLException {
        run(db, "insert into receipts (id, receipt_no, series, fy, seq_no, idempotency_key, request_hash, "
                + "business_date, created_at, created_by, total_paise, payment_mode, cash_paise, upi_paise, "
                + "card_paise, bank_paise, tendered_paise, change_paise) values (" + id + ", 'TEST/" + id
                + "', 'MAIN', '2026-27', " + id + ", 'key-" + id + "', 'hash', '2026-04-01', "
                + "'2026-04-01T00:00:00Z', 1, 100, 'CASH', 100, 0, 0, 0, 100, 0)");
        run(db, line(id, 1));
    }

    private static String line(int receiptId, int lineNo) {
        return "insert into receipt_lines (receipt_id, line_no, line_type, pooja_id, name_en, name_ml, "
                + "unit_price_paise, quantity, amount_paise, pooja_date) values (" + receiptId + ", " + lineNo
                + ", 'POOJA', 1, 'Pooja', 'പൂജ', 100, 1, 100, '2026-04-01')";
    }

    private static List<String> snapshot(Connection db) throws SQLException {
        List<String> all = new ArrayList<>(rows(db, "select * from categories order by id"));
        all.addAll(rows(db, "select * from poojas order by id"));
        all.addAll(rows(db, "select * from receipts order by id"));
        all.addAll(rows(db, "select * from receipt_lines order by id"));
        return all;
    }

    /** Each row as its column values joined by '|'. */
    private static List<String> rows(Connection db, String sql) throws SQLException {
        try (Statement statement = db.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            List<String> found = new ArrayList<>();
            while (result.next()) {
                StringBuilder row = new StringBuilder();
                for (int i = 1; i <= result.getMetaData().getColumnCount(); i++) {
                    row.append(result.getString(i)).append('|');
                }
                found.add(row.toString());
            }
            return found;
        }
    }

    private static void run(Connection db, String sql) throws SQLException {
        try (Statement statement = db.createStatement()) {
            statement.execute(sql);
        }
    }
}
