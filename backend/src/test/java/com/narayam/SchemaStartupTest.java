package com.narayam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.narayam.support.SqliteTestBase;
import java.nio.file.Files;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataAccessException;

/** The context only starts if Flyway migrates and Hibernate validation passes. */
class SchemaStartupTest extends SqliteTestBase {

    @Autowired
    private Environment environment;

    @Test
    void migrationsRunAndHibernateValidates() {
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
        assertThat(jdbc.queryForList(
                "select version from flyway_schema_history where success = 1 order by installed_rank",
                String.class)).startsWith("1", "2");
        assertThat(count("flyway_schema_history where success = 0")).isZero();
    }

    @Test
    void filesStayInTheTemporaryDirectory() {
        assertThat(Files.exists(DATA_DIR.resolve("narayam.db"))).isTrue();
        assertThat(Files.exists(DATA_DIR.resolve("logs").resolve("narayam.log"))).isTrue();
        assertThat(Files.exists(DATA_DIR.resolve("narayam.lock"))).isFalse();
    }

    @Test
    void pragmasAreActiveOnThePooledConnection() {
        assertThat(jdbc.queryForObject("PRAGMA journal_mode", String.class)).isEqualToIgnoringCase("wal");
        assertThat(jdbc.queryForObject("PRAGMA foreign_keys", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("PRAGMA busy_timeout", Integer.class)).isEqualTo(5000);
    }

    @Test
    void seedsAreExactAndNothingElseIsSeeded() {
        assertThat(count("nakshatras")).isEqualTo(27);
        assertThat(count("nakshatras where id between 1 and 27")).isEqualTo(27);
        assertThat(count("kollavarsham_months")).isEqualTo(12);
        assertThat(count("kollavarsham_months where id between 1 and 12")).isEqualTo(12);
        assertThat(count("users")).isZero();
        assertThat(count("settings")).isZero();
    }

    @Test
    void foreignKeysAreEnforced() {
        rejects("FOREIGN KEY constraint failed", () -> jdbc.update(
                "insert into poojas (deity_id, name_en, name_ml, price_paise) values (999, 'a', 'b', 100)"));
    }

    @Test
    void auditLogIsAppendOnly() {
        jdbc.update("insert into audit_logs (id, occurred_at, username, role, action, entity_type) "
                + "values (1, '2026-01-01T00:00:00Z', 'u', 'ADMIN', 'CREATE', 'X')");

        rejects("AUDIT_APPEND_ONLY", () -> jdbc.update("update audit_logs set action = 'Y' where id = 1"));
        rejects("AUDIT_APPEND_ONLY", () -> jdbc.update("delete from audit_logs where id = 1"));
        rejects("AUDIT_APPEND_ONLY", () -> jdbc.update(
                "insert or replace into audit_logs (id, occurred_at, username, role, action, entity_type) "
                        + "values (1, '2026-01-01T00:00:00Z', 'u', 'ADMIN', 'Y', 'X')"));
        assertThat(jdbc.queryForObject("select action from audit_logs where id = 1", String.class))
                .isEqualTo("CREATE");
    }

    @Test
    void fractionalPaiseAreRejected() {
        rejects("CHECK constraint failed", () -> jdbc.update(
                "insert into poojas (name_en, name_ml, price_paise) values ('a', 'b', 10.5)"));
        int user = insertUser();
        rejects("CHECK constraint failed", () -> insertReceipt(user, 100.5, 100.5));
    }

    @Test
    void paymentSplitMustEqualTheTotal() {
        int user = insertUser();

        rejects("CHECK constraint failed", () -> insertReceipt(user, 100, 90));
    }

    @Test
    void receiptsCannotBeEditedDeletedOrReplaced() {
        int user = insertUser();
        insertReceipt(user, 100, 100);

        rejects("RECEIPT_IMMUTABLE", () -> jdbc.update(
                "update receipts set devotee_name = 'changed' where id = 1"));
        rejects("RECEIPT_IMMUTABLE", () -> jdbc.update("delete from receipts where id = 1"));
        rejects("RECEIPT_DUPLICATE", () -> jdbc.update(
                "insert or replace into receipts select * from receipts where id = 1"));
    }

    @Test
    void receiptAllowsPrintCountAndOneCancellationOnly() {
        int user = insertUser();
        insertReceipt(user, 100, 100);

        assertThat(jdbc.update("update receipts set print_count = 1 where id = 1")).isEqualTo(1);
        assertThat(jdbc.update("update receipts set cancelled_at = '2026-01-02T00:00:00Z', "
                + "cancelled_by = ?, cancel_reason = 'mistake' where id = 1", user)).isEqualTo(1);
        rejects("RECEIPT_IMMUTABLE", () -> jdbc.update(
                "update receipts set cancel_reason = 'other' where id = 1"));
        rejects("RECEIPT_IMMUTABLE", () -> jdbc.update("update receipts set print_count = 0 where id = 1"));
    }

    @Test
    void receiptLinesAreImmutableAndAddUp() {
        int user = insertUser();
        insertReceipt(user, 100, 100);
        jdbc.update(line(1, 50, 2, 100));

        rejects("CHECK constraint failed", () -> jdbc.update(line(2, 50, 2, 99)));
        rejects("RECEIPT_IMMUTABLE", () -> jdbc.update("update receipt_lines set quantity = quantity"));
        rejects("RECEIPT_IMMUTABLE", () -> jdbc.update("delete from receipt_lines"));
        rejects("RECEIPT_IMMUTABLE", () -> jdbc.update(
                "insert or replace into receipt_lines select * from receipt_lines"));
    }

    private int count(String fromClause) {
        return jdbc.queryForObject("select count(*) from " + fromClause, Integer.class);
    }

    private void insertReceipt(int user, Number total, Number cash) {
        jdbc.update("insert into receipts (id, receipt_no, series, fy, seq_no, idempotency_key, request_hash, "
                + "business_date, created_at, created_by, total_paise, payment_mode, cash_paise, upi_paise, "
                + "card_paise, bank_paise, tendered_paise, change_paise) values (1, 'TEST/1', 'MAIN', "
                + "'2026-27', 1, 'key-1', 'hash', '2026-04-01', '2026-04-01T00:00:00Z', ?, ?, 'CASH', ?, "
                + "0, 0, 0, 100, 0)", user, total, cash);
    }

    private static String line(int lineNo, int unit, int quantity, int amount) {
        return "insert into receipt_lines (receipt_id, line_no, line_type, name_en, name_ml, "
                + "unit_price_paise, quantity, amount_paise, pooja_date) values (1, " + lineNo
                + ", 'DONATION', 'Donation', 'സംഭാവന', " + unit + ", " + quantity + ", " + amount
                + ", '2026-04-01')";
    }

    private static void rejects(String message, ThrowingCallable write) {
        assertThatThrownBy(write)
                .isInstanceOf(DataAccessException.class)
                .hasStackTraceContaining(message);
    }
}
