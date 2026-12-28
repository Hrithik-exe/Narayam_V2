package com.narayam.receipt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zaxxer.hikari.HikariDataSource;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Real commits through the same transaction manager type the app uses (JPA on a Hikari pool of
 * one). Results are read back on a separate connection, which only sees committed rows.
 */
class ReceiptCommitTest {

    @TempDir
    Path dir;

    private String url;
    private HikariDataSource pool;
    private LocalContainerEntityManagerFactoryBean factory;
    private TransactionTemplate transaction;
    private JdbcTemplate jdbc;

    @BeforeEach
    void start() {
        url = "jdbc:sqlite:" + dir.resolve("commit.db")
                + "?journal_mode=WAL&foreign_keys=true&busy_timeout=5000";
        Flyway.configure().dataSource(url, null, null).locations("classpath:db/migration").load().migrate();

        pool = new HikariDataSource();
        pool.setJdbcUrl(url);
        pool.setMaximumPoolSize(1);
        pool.setConnectionTimeout(5000);

        HibernateJpaVendorAdapter vendor = new HibernateJpaVendorAdapter();
        vendor.setDatabasePlatform("org.hibernate.community.dialect.SQLiteDialect");
        factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(pool);
        factory.setJpaVendorAdapter(vendor);
        factory.setPackagesToScan("com.narayam.settings", "com.narayam.common");
        factory.afterPropertiesSet();

        JpaTransactionManager manager = new JpaTransactionManager(factory.getObject());
        manager.afterPropertiesSet();
        transaction = new TransactionTemplate(manager);
        jdbc = new JdbcTemplate(pool);
        assertThat(jdbc.queryForObject("PRAGMA foreign_keys", Integer.class)).isEqualTo(1);
    }

    @AfterEach
    void stop() {
        try {
            if (factory != null) {
                factory.destroy();
            }
        } finally {
            if (pool != null) {
                pool.close();
            }
        }
    }

    @Test
    void commitFailsWhileTheReceiptIsOpenAndNothingPersists() throws SQLException {
        assertThatThrownBy(() -> transaction.executeWithoutResult(tx -> insertReceiptWithLine()))
                .isInstanceOf(RuntimeException.class)
                .hasStackTraceContaining("FOREIGN KEY constraint failed");

        assertNothingCommitted();
        assertThat(jdbc.queryForObject("select count(*) from receipts", Integer.class)).isZero();
    }

    @Test
    void poolStaysUsableAfterAFailedCommit() throws SQLException {
        assertThatThrownBy(() -> transaction.executeWithoutResult(tx -> insertReceiptWithLine()))
                .hasStackTraceContaining("FOREIGN KEY constraint failed");

        sealedCommit();

        assertSealedReceiptCommitted();
    }

    @Test
    void sealedReceiptCommits() throws SQLException {
        sealedCommit();

        assertSealedReceiptCommitted();
    }

    private void sealedCommit() {
        transaction.executeWithoutResult(tx -> {
            insertReceiptWithLine();
            assertThat(jdbc.update("delete from receipt_open where receipt_id = ?", 1)).isEqualTo(1);
        });
    }

    private void insertReceiptWithLine() {
        jdbc.update("insert into users (id, username, password_hash, display_name, role, created_at, updated_at) "
                + "values (1, 'test-user', 'not-a-real-hash', 'Test', 'ADMIN', "
                + "'2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z')");
        jdbc.update("insert into receipts (id, receipt_no, series, fy, seq_no, idempotency_key, request_hash, "
                + "business_date, created_at, created_by, total_paise, payment_mode, cash_paise, upi_paise, "
                + "card_paise, bank_paise, tendered_paise, change_paise) values (1, 'TEST/1', 'MAIN', "
                + "'2026-27', 1, 'key-1', 'hash', '2026-04-01', '2026-04-01T00:00:00Z', 1, 100, 'CASH', "
                + "100, 0, 0, 0, 100, 0)");
        jdbc.update("insert into receipt_lines (receipt_id, line_no, line_type, name_en, name_ml, "
                + "unit_price_paise, quantity, amount_paise, pooja_date) values (1, 1, 'DONATION', "
                + "'Donation', 'സംഭാവന', 100, 1, 100, '2026-04-01')");
    }

    private void assertNothingCommitted() throws SQLException {
        assertThat(committed("users")).isZero();
        assertThat(committed("receipts")).isZero();
        assertThat(committed("receipt_lines")).isZero();
        assertThat(committed("receipt_open")).isZero();
    }

    private void assertSealedReceiptCommitted() throws SQLException {
        assertThat(committed("users")).isEqualTo(1);
        assertThat(committed("receipts")).isEqualTo(1);
        assertThat(committed("receipt_lines")).isEqualTo(1);
        assertThat(committed("receipt_open")).isZero();
    }

    private long committed(String table) throws SQLException {
        try (Connection other = DriverManager.getConnection(url);
                Statement statement = other.createStatement();
                ResultSet rows = statement.executeQuery("select count(*) from " + table)) {
            assertThat(rows.next()).isTrue();
            return rows.getLong(1);
        }
    }
}
