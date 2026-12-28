package com.narayam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Column and index rules added by V3, checked on a real migrated database. */
class V3ConstraintTest {

    @TempDir
    Path dir;

    private Connection db;

    @BeforeEach
    void migrate() throws SQLException {
        String url = "jdbc:sqlite:" + dir.resolve("constraints.db") + "?foreign_keys=true&busy_timeout=5000";
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration").load().migrate();
        db = DriverManager.getConnection(url);
        run("PRAGMA foreign_keys = ON");
        assertThat(number("PRAGMA foreign_keys")).isEqualTo(1);
        user(1);
        user(2);
    }

    @AfterEach
    void close() throws SQLException {
        if (db != null) {
            db.close();
        }
    }

    @Test
    void oneClosurePerUserPerBusinessDate() throws SQLException {
        run(closure(1, "2026-04-01"));

        rejects("UNIQUE constraint failed", closure(1, "2026-04-01"));
        run(closure(2, "2026-04-01"));
        run(closure(1, "2026-04-02"));

        assertThat(number("select count(*) from shift_closures")).isEqualTo(3);
    }

    @Test
    void printerPortMustBeFrom1To65535() throws SQLException {
        run("insert into settings (id, temple_name_en, temple_name_ml, updated_at) "
                + "values (1, 'Test', 'Test', '2026-01-01T00:00:00Z')");
        assertThat(number("select printer_port from settings")).isEqualTo(9100);

        rejects("CHECK constraint failed", "update settings set printer_port = 0");
        rejects("CHECK constraint failed", "update settings set printer_port = 65536");
        rejects("NOT NULL constraint failed", "update settings set printer_port = null");
        for (int port : new int[] {1, 9100, 65535}) {
            run("update settings set printer_port = " + port);
            assertThat(number("select printer_port from settings")).isEqualTo(port);
        }
    }

    @Test
    void reminderTimeAndUserAreSetTogether() throws SQLException {
        booking();
        run(occurrence(1, "2026-04-01"));

        rejects("CHECK constraint failed",
                "update booking_occurrences set reminded_at = '2026-03-31T00:00:00Z'");
        rejects("CHECK constraint failed", "update booking_occurrences set reminded_by = 1");
        rejects("FOREIGN KEY constraint failed", "update booking_occurrences "
                + "set reminded_at = '2026-03-31T00:00:00Z', reminded_by = 99");
        run("update booking_occurrences set reminded_at = '2026-03-31T00:00:00Z', reminded_by = 1");
        run("update booking_occurrences set reminded_at = null, reminded_by = null");

        assertThat(number("select count(*) from booking_occurrences "
                + "where reminded_at is null and reminded_by is null")).isEqualTo(1);
    }

    @Test
    void aReceiptBelongsToOnlyOneOccurrence() throws SQLException {
        booking();
        sealedReceipt();
        run(occurrence(1, "2026-04-01"));
        run(occurrence(2, "2026-05-01"));
        run(occurrence(3, "2026-06-01"));
        assertThat(number("select count(*) from booking_occurrences where receipt_id is null")).isEqualTo(3);

        run("update booking_occurrences set status = 'CONVERTED', receipt_id = 1 where id = 1");
        rejects("UNIQUE constraint failed",
                "update booking_occurrences set status = 'CONVERTED', receipt_id = 1 where id = 2");

        assertThat(number("select count(*) from booking_occurrences where receipt_id = 1")).isEqualTo(1);
    }

    private void user(int id) throws SQLException {
        run("insert into users (id, username, password_hash, display_name, role, created_at, updated_at) "
                + "values (" + id + ", 'test-user-" + id + "', 'not-a-real-hash', 'Test', 'ADMIN', "
                + "'2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z')");
    }

    private static String closure(int user, String date) {
        return "insert into shift_closures (user_id, business_date, closed_at, opening_cash_paise, "
                + "expected_cash_paise, counted_cash_paise, variance_paise) values (" + user + ", '" + date
                + "', '2026-04-01T12:00:00Z', 0, 0, 0, 0)";
    }

    private void booking() throws SQLException {
        run("insert into poojas (id, name_en, name_ml, price_paise) values (1, 'Pooja', 'പൂജ', 100)");
        run("insert into bookings (id, devotee_name, pooja_id, recurrence, start_date, created_at, created_by) "
                + "values (1, 'Test', 1, 'ONCE', '2026-04-01', '2026-01-01T00:00:00Z', 1)");
    }

    private static String occurrence(int id, String date) {
        return "insert into booking_occurrences (id, booking_id, due_date, source) values (" + id + ", 1, '"
                + date + "', 'MANUAL')";
    }

    private void sealedReceipt() throws SQLException {
        db.setAutoCommit(false);
        run("insert into receipts (id, receipt_no, series, fy, seq_no, idempotency_key, request_hash, "
                + "business_date, created_at, created_by, total_paise, payment_mode, cash_paise, upi_paise, "
                + "card_paise, bank_paise, tendered_paise, change_paise) values (1, 'TEST/1', 'MAIN', "
                + "'2026-27', 1, 'key-1', 'hash', '2026-04-01', '2026-04-01T00:00:00Z', 1, 100, 'CASH', "
                + "100, 0, 0, 0, 100, 0)");
        run("insert into receipt_lines (receipt_id, line_no, line_type, name_en, name_ml, unit_price_paise, "
                + "quantity, amount_paise, pooja_date) values (1, 1, 'DONATION', 'Donation', 'സംഭാവന', "
                + "100, 1, 100, '2026-04-01')");
        run("delete from receipt_open where receipt_id = 1");
        db.commit();
        db.setAutoCommit(true);
    }

    private void run(String sql) throws SQLException {
        try (Statement statement = db.createStatement()) {
            statement.execute(sql);
        }
    }

    private long number(String sql) throws SQLException {
        try (Statement statement = db.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            assertThat(rows.next()).isTrue();
            return rows.getLong(1);
        }
    }

    private void rejects(String message, String sql) {
        assertThatThrownBy(() -> run(sql)).isInstanceOf(SQLException.class).hasMessageContaining(message);
    }
}
