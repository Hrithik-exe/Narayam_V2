package com.narayam.receipt;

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

/** Receipt 1 is sealed and committed. Receipt 2 is sealed, cancelled and committed. */
class ReceiptSealTest {

    @TempDir
    Path dir;

    private Connection db;

    @BeforeEach
    void createSealedReceipts() throws SQLException {
        String url = "jdbc:sqlite:" + dir.resolve("seal.db") + "?foreign_keys=true&busy_timeout=5000";
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration").load().migrate();
        db = DriverManager.getConnection(url);
        run("PRAGMA foreign_keys = ON");
        assertThat(number("PRAGMA foreign_keys")).isEqualTo(1);
        run("insert into users (id, username, password_hash, display_name, role, created_at, updated_at) "
                + "values (1, 'test-user', 'not-a-real-hash', 'Test', 'ADMIN', "
                + "'2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z')");
        db.setAutoCommit(false);
        receipt(1, 100);
        line(1, 1, 100);
        seal(1);
        receipt(2, 100);
        line(2, 1, 100);
        seal(2);
        run("update receipts set cancelled_at = '2026-04-02T00:00:00Z', cancelled_by = 1, "
                + "cancel_reason = 'mistake' where id = 2");
        db.commit();
        db.setAutoCommit(true);
    }

    @AfterEach
    void close() throws SQLException {
        if (db != null) {
            if (!db.getAutoCommit()) {
                db.rollback();
            }
            db.close();
        }
    }

    @Test
    void sealedAndCancelledReceiptsCannotBeReopened() throws SQLException {
        for (int id = 1; id <= 2; id++) {
            rejects("RECEIPT_SEALED", "insert into receipt_open (receipt_id) values (" + id + ")");
            rejects("RECEIPT_SEALED", "insert or replace into receipt_open (receipt_id) values (" + id + ")");
        }
        assertThat(number("select count(*) from receipt_open")).isZero();
    }

    @Test
    void openRowCannotBeReplacedOrUpdated() throws SQLException {
        db.setAutoCommit(false);
        receipt(3, 100);

        rejects("RECEIPT_SEALED", "insert or replace into receipt_open (receipt_id) values (3)");
        rejects("RECEIPT_SEALED", "update receipt_open set guard_id = null where receipt_id = 3");
        rejects("RECEIPT_SEALED", "update or replace receipt_open set receipt_id = 1 where receipt_id = 3");
        assertThat(number("select guard_id from receipt_open where receipt_id = 3")).isEqualTo(-1);
    }

    @Test
    void guardTableStaysEmpty() throws SQLException {
        rejects("RECEIPT_SEAL_GUARD", "insert into receipt_seal_guard (id) values (-1)");
        rejects("RECEIPT_SEAL_GUARD", "insert or ignore into receipt_seal_guard (id) values (-1)");
        rejects("RECEIPT_SEAL_GUARD", "insert or replace into receipt_seal_guard (id) values (-1)");
        assertThat(number("select count(*) from receipt_seal_guard")).isZero();
    }

    @Test
    void deferredForeignKeyColumnIsNotNull() throws SQLException {
        assertThat(number("select \"notnull\" from pragma_table_info('receipt_open') "
                + "where name = 'guard_id'")).isEqualTo(1);
        // No such receipt, so the reopen trigger passes and the column rule is what rejects it.
        rejects("NOT NULL constraint failed", "insert into receipt_open (receipt_id, guard_id) values (99, null)");
    }

    @Test
    void receiptWithoutLinesCannotBeSealed() throws SQLException {
        db.setAutoCommit(false);
        receipt(3, 100);

        rejects("RECEIPT_NO_LINES", "delete from receipt_open where receipt_id = 3");
        assertThat(number("select count(*) from receipt_open where receipt_id = 3")).isEqualTo(1);
    }

    @Test
    void linesBelowOrAboveTheTotalCannotBeSealed() throws SQLException {
        db.setAutoCommit(false);
        receipt(3, 100);
        line(3, 1, 60);
        rejects("RECEIPT_TOTAL_MISMATCH", "delete from receipt_open where receipt_id = 3");

        line(3, 2, 60);
        rejects("RECEIPT_TOTAL_MISMATCH", "delete from receipt_open where receipt_id = 3");
        assertThat(number("select count(*) from receipt_open where receipt_id = 3")).isEqualTo(1);
    }

    @Test
    void matchingLinesSealAndCommit() throws SQLException {
        db.setAutoCommit(false);
        receipt(3, 100);
        line(3, 1, 60);
        line(3, 2, 40);

        seal(3);
        db.commit();

        assertThat(number("select count(*) from receipt_open")).isZero();
        assertThat(number("select sum(amount_paise) from receipt_lines where receipt_id = 3")).isEqualTo(100);
    }

    @Test
    void receiptCancelledWhileOpenTakesNoLines() throws SQLException {
        db.setAutoCommit(false);
        receipt(3, 100);
        run("update receipts set cancelled_at = '2026-04-02T00:00:00Z', cancelled_by = 1, "
                + "cancel_reason = 'mistake' where id = 3");

        rejects("RECEIPT_SEALED", lineSql(3, 1, 100));
    }

    @Test
    void sealedAndCancelledReceiptLinesCannotChange() throws SQLException {
        for (int id = 1; id <= 2; id++) {
            String where = " where receipt_id = " + id;
            rejects("RECEIPT_SEALED", lineSql(id, 2, 100));
            rejects("RECEIPT_IMMUTABLE", "update receipt_lines set quantity = quantity" + where);
            rejects("RECEIPT_IMMUTABLE", "delete from receipt_lines" + where);
            // Two triggers refuse a replace, and SQLite does not promise which fires first.
            String replace = lineSql(id, 1, 100).replaceFirst("insert", "insert or replace");
            assertThatThrownBy(() -> run(replace)).isInstanceOf(SQLException.class)
                    .satisfies(e -> assertThat(e.getMessage()).containsPattern("RECEIPT_(SEALED|IMMUTABLE)"));
        }
        assertThat(number("select count(*) from receipt_lines")).isEqualTo(2);
        assertThat(number("select sum(amount_paise) from receipt_lines")).isEqualTo(200);
    }

    private void receipt(int id, int total) throws SQLException {
        run("insert into receipts (id, receipt_no, series, fy, seq_no, idempotency_key, request_hash, "
                + "business_date, created_at, created_by, total_paise, payment_mode, cash_paise, upi_paise, "
                + "card_paise, bank_paise, tendered_paise, change_paise) values (" + id + ", 'TEST/" + id
                + "', 'MAIN', '2026-27', " + id + ", 'key-" + id + "', 'hash', '2026-04-01', "
                + "'2026-04-01T00:00:00Z', 1, " + total + ", 'CASH', " + total + ", 0, 0, 0, " + total + ", 0)");
    }

    private static String lineSql(int receiptId, int lineNo, int amount) {
        return "insert into receipt_lines (receipt_id, line_no, line_type, name_en, name_ml, "
                + "unit_price_paise, quantity, amount_paise, pooja_date) values (" + receiptId + ", " + lineNo
                + ", 'DONATION', 'Donation', 'സംഭാവന', " + amount + ", 1, " + amount + ", '2026-04-01')";
    }

    private void line(int receiptId, int lineNo, int amount) throws SQLException {
        run(lineSql(receiptId, lineNo, amount));
    }

    private void seal(int receiptId) throws SQLException {
        run("delete from receipt_open where receipt_id = " + receiptId);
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
