package com.narayam.support;

import ch.qos.logback.classic.LoggerContext;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

/**
 * Real SQLite, Flyway and Hibernate in one temp directory per test JVM. main() is not run,
 * so no narayam.lock is created. Every test is rolled back.
 */
@SpringBootTest
@Transactional
public abstract class SqliteTestBase {

    private static volatile HikariDataSource pool;

    /** Set during class initialisation, before Spring configures Logback. */
    protected static final Path DATA_DIR = createDataDir();

    @Autowired
    protected JdbcTemplate jdbc;

    @PersistenceContext
    protected EntityManager em;

    @DynamicPropertySource
    static void dataDir(DynamicPropertyRegistry registry) {
        registry.add("narayam.data-dir", DATA_DIR::toString);
    }

    @Autowired
    void rememberPool(DataSource dataSource) {
        if (dataSource instanceof HikariDataSource hikari) {
            pool = hikari;
        }
    }

    /** A temporary user for created_by and updated_by foreign keys. Rolled back with the test. */
    protected int insertUser() {
        jdbc.update("insert into users (username, password_hash, display_name, role, created_at, updated_at) "
                + "values ('test-user', 'not-a-real-hash', 'Test', 'ADMIN', "
                + "'2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z')");
        return jdbc.queryForObject("select id from users where username = 'test-user'", Integer.class);
    }

    private static Path createDataDir() {
        try {
            Path dir = Files.createTempDirectory("narayam-test-");
            System.setProperty("narayam.data-dir", dir.toString());
            Runtime.getRuntime().addShutdownHook(new Thread(() -> cleanUp(dir)));
            return dir;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Windows cannot delete open files, so close the database and log file first. */
    private static void cleanUp(Path dir) {
        if (pool != null) {
            pool.close();
        }
        if (LoggerFactory.getILoggerFactory() instanceof LoggerContext logging) {
            logging.stop();
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException e) {
            System.err.println("Could not delete test directory " + dir + ": " + e);
        }
    }
}
