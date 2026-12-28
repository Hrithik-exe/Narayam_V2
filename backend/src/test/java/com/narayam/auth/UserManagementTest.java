package com.narayam.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

/** User management rules. Every test gets a fresh database and real commits. */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class UserManagementTest {

    static {
        // Initialising the shared base points Logback at its temporary directory, so no log
        // lands in the repo and no log file is held open inside this class's @TempDir.
        try {
            Class.forName("com.narayam.support.SqliteTestBase", true, UserManagementTest.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @TempDir
    static Path root;

    /** Runs once per application context. The context, and its pool, closes after each test. */
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        try {
            Path dir = Files.createTempDirectory(root, "db-");
            registry.add("narayam.data-dir", dir::toString);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final String HOST = "127.0.0.1:18080";
    private static final String PASSWORD = "pw-" + UUID.randomUUID();

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private JsonMapper json;

    private MockMvc mvc;

    private record Client(Cookie cookie, String csrf, int id) {
    }

    @BeforeEach
    void buildMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void anAdminCannotDeactivateThemself() throws Exception {
        Client admin = setupAdmin();
        createUser(admin, "other", "ADMIN");

        expect(send(HttpMethod.PUT, "/api/users/" + admin.id(), admin, update("ADMIN", false, 0)),
                403, "FORBIDDEN");

        assertThat(count("users where active = 1")).isEqualTo(2);
    }

    @Test
    void theLastActiveAdminCannotBeDemotedOrDeactivated() throws Exception {
        Client admin = setupAdmin();
        int other = createUser(admin, "other", "ADMIN");
        // An inactive admin must not count
        assertThat(send(HttpMethod.PUT, "/api/users/" + other, admin, update("ADMIN", false, 0)).getStatus())
                .isEqualTo(200);

        expect(send(HttpMethod.PUT, "/api/users/" + admin.id(), admin, update("COUNTER_STAFF", true, 0)),
                409, "LAST_ADMIN");
        expect(send(HttpMethod.PUT, "/api/users/" + admin.id(), admin, update("ADMIN", false, 0)),
                409, "LAST_ADMIN");

        assertThat(count("users where role = 'ADMIN' and active = 1")).isEqualTo(1);
    }

    @Test
    void deactivationEndsEverySessionOfThatUser() throws Exception {
        Client admin = setupAdmin();
        int staff = createUser(admin, "staff", "COUNTER_STAFF");
        Client first = client(login("staff", PASSWORD));
        Client second = client(login("staff", PASSWORD));

        assertThat(send(HttpMethod.PUT, "/api/users/" + staff, admin,
                update("COUNTER_STAFF", false, 0)).getStatus()).isEqualTo(200);

        assertSignedOut(staff, first, second);
        expect(login("staff", PASSWORD), 401, "INVALID_CREDENTIALS");
        assertThat(send(HttpMethod.GET, "/api/auth/me", admin, null).getStatus()).isEqualTo(200);
    }

    @Test
    void roleChangeEndsThatUsersSessions() throws Exception {
        Client admin = setupAdmin();
        int staff = createUser(admin, "staff", "COUNTER_STAFF");
        Client session = client(login("staff", PASSWORD));

        assertThat(send(HttpMethod.PUT, "/api/users/" + staff, admin, update("AUDITOR", true, 0))
                .getStatus()).isEqualTo(200);

        assertSignedOut(staff, session);
    }

    @Test
    void passwordResetEndsSessionsAndReplacesThePassword() throws Exception {
        Client admin = setupAdmin();
        int staff = createUser(admin, "staff", "COUNTER_STAFF");
        Client session = client(login("staff", PASSWORD));

        assertThat(send(HttpMethod.POST, "/api/users/" + staff + "/reset-password", admin,
                Map.of("newPassword", PASSWORD + "-new")).getStatus()).isEqualTo(204);

        assertSignedOut(staff, session);
        expect(login("staff", PASSWORD), 401, "INVALID_CREDENTIALS");
        assertThat(login("staff", PASSWORD + "-new").getStatus()).isEqualTo(200);
    }

    @Test
    void changingOwnPasswordKeepsOnlyTheCurrentSession() throws Exception {
        Client current = setupAdmin();
        Client other = client(login("admin", PASSWORD));

        assertThat(send(HttpMethod.POST, "/api/auth/password", current,
                Map.of("currentPassword", PASSWORD, "newPassword", PASSWORD + "-new")).getStatus())
                .isEqualTo(204);

        assertThat(send(HttpMethod.GET, "/api/auth/me", current, null).getStatus()).isEqualTo(200);
        expect(send(HttpMethod.GET, "/api/auth/me", other, null), 401, "UNAUTHENTICATED");
    }

    @Test
    void duplicateUsernameAndStaleVersionAreRefused() throws Exception {
        Client admin = setupAdmin();
        int staff = createUser(admin, "staff", "COUNTER_STAFF");

        expect(send(HttpMethod.POST, "/api/users", admin, newUser("STAFF", "AUDITOR")),
                409, "USERNAME_TAKEN");
        expect(send(HttpMethod.PUT, "/api/users/" + staff, admin, update("COUNTER_STAFF", true, 7)),
                409, "CONFLICT");
    }

    @Test
    void secretsNeverAppearInResponsesOrAuditRows() throws Exception {
        String changed = PASSWORD + "-changed";
        String reset = PASSWORD + "-reset";
        List<Client> sessions = new ArrayList<>();
        List<String> secrets = new ArrayList<>(List.of(PASSWORD, changed, reset));
        // Replies that carry Me include the caller's own csrfToken by contract
        List<MockHttpServletResponse> signIns = new ArrayList<>();
        List<MockHttpServletResponse> others = new ArrayList<>();

        signIns.add(send(HttpMethod.POST, "/api/setup", null, setupBody("admin", "Admin")));
        Client admin = client(signIns.get(0));
        sessions.add(admin);
        others.add(send(HttpMethod.POST, "/api/users", admin, newUser("staff", "COUNTER_STAFF")));
        int staff = read(others.get(0), "$.id");
        signIns.add(login("staff", PASSWORD));
        Client staffSession = client(signIns.get(1));
        sessions.add(staffSession);
        signIns.add(send(HttpMethod.GET, "/api/auth/me", staffSession, null));
        collectStoredSecrets(secrets);
        others.add(login("staff", PASSWORD + "-wrong"));
        others.add(send(HttpMethod.POST, "/api/auth/password", staffSession,
                Map.of("currentPassword", PASSWORD, "newPassword", changed)));
        collectStoredSecrets(secrets);
        others.add(send(HttpMethod.POST, "/api/users/" + staff + "/reset-password", admin,
                Map.of("newPassword", reset)));
        collectStoredSecrets(secrets);
        Integer version = jdbc.queryForObject("select version from users where id = ?", Integer.class, staff);
        others.add(send(HttpMethod.PUT, "/api/users/" + staff, admin, update("AUDITOR", true, version)));
        others.add(send(HttpMethod.GET, "/api/users", admin, null));
        MockHttpServletResponse audit = send(HttpMethod.GET, "/api/audit", admin, null);
        others.add(audit);
        others.add(send(HttpMethod.POST, "/api/auth/logout", admin, null));
        sessions.forEach(s -> secrets.add(s.cookie().getValue()));

        Integer audited = read(audit, "$.totalItems");
        assertThat(audited).isGreaterThanOrEqualTo(6);
        String auditRows = jdbc.queryForList("select * from audit_logs").toString();
        for (String secret : secrets) {
            assertThat(auditRows).doesNotContain(secret);
            for (MockHttpServletResponse response : signIns) {
                assertThat(text(response)).doesNotContain(secret);
            }
            for (MockHttpServletResponse response : others) {
                assertThat(text(response)).doesNotContain(secret);
            }
        }
        for (Client session : sessions) {
            assertThat(auditRows).doesNotContain(session.csrf());
            for (MockHttpServletResponse response : others) {
                assertThat(text(response)).doesNotContain(session.csrf());
            }
        }
    }

    private void collectStoredSecrets(List<String> secrets) {
        secrets.addAll(jdbc.queryForList("select password_hash from users", String.class));
        secrets.addAll(jdbc.queryForList("select token_hash from sessions", String.class));
    }

    private void assertSignedOut(int userId, Client... sessions) throws Exception {
        assertThat(count("sessions where user_id = " + userId)).isZero();
        for (Client session : sessions) {
            expect(send(HttpMethod.GET, "/api/auth/me", session, null), 401, "UNAUTHENTICATED");
        }
    }

    private static Map<String, Object> newUser(String username, String role) {
        return Map.of("username", username, "displayName", username, "role", role, "password", PASSWORD);
    }

    private static Map<String, Object> update(String role, boolean active, int version) {
        return Map.of("displayName", "Changed", "role", role, "active", active, "version", version);
    }

    private int createUser(Client admin, String username, String role) throws Exception {
        MockHttpServletResponse response = send(HttpMethod.POST, "/api/users", admin, newUser(username, role));
        assertThat(response.getStatus()).isEqualTo(200);
        return read(response, "$.id");
    }

    private MockHttpServletResponse send(HttpMethod method, String path, Client client, Object body)
            throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path).header("Host", HOST);
        if (client != null) {
            builder.cookie(client.cookie()).header("X-CSRF-Token", client.csrf());
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(builder).andReturn().getResponse();
    }

    private static String text(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static <V> V read(MockHttpServletResponse response, String path) throws Exception {
        return JsonPath.read(text(response), path);
    }

    private static void expect(MockHttpServletResponse response, int status, String code) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        String actual = read(response, "$.code");
        assertThat(actual).isEqualTo(code);
    }

    private static Client client(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).isEqualTo(200);
        String csrf = read(response, "$.csrfToken");
        Integer id = read(response, "$.id");
        return new Client(response.getCookie("NARAYAM_SESSION"), csrf, id);
    }

    private static Map<String, Object> setupBody(String username, String displayName) {
        return Map.of("templeNameEn", "Test Temple", "templeNameMl", "പരീക്ഷണം",
                "adminUsername", username, "adminDisplayName", displayName, "adminPassword", PASSWORD);
    }

    private Client setupAdmin() throws Exception {
        return client(send(HttpMethod.POST, "/api/setup", null, setupBody("admin", "Admin")));
    }

    private MockHttpServletResponse login(String username, String password) throws Exception {
        return send(HttpMethod.POST, "/api/auth/login", null,
                Map.of("username", username, "password", password));
    }

    private int count(String fromClause) {
        return jdbc.queryForObject("select count(*) from " + fromClause, Integer.class);
    }
}
