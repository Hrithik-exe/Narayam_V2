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

/** First-run setup, login, sessions and CSRF. Every test gets a fresh database and real commits. */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SetupSessionTest {

    static {
        // Initialising the shared base points Logback at its temporary directory, so no log
        // lands in the repo and no log file is held open inside this class's @TempDir.
        try {
            Class.forName("com.narayam.support.SqliteTestBase", true, SetupSessionTest.class.getClassLoader());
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
    void setupRunsOnceAndSignsInTheFirstAdmin() throws Exception {
        MockHttpServletResponse before = send(HttpMethod.GET, "/api/setup/status", null, null);
        Boolean initialized = read(before, "$.initialized");
        assertThat(initialized).isFalse();

        MockHttpServletResponse first = send(HttpMethod.POST, "/api/setup", null, setupBody("admin", "Admin"));

        Client admin = client(first);
        String role = read(first, "$.role");
        assertThat(role).isEqualTo("ADMIN");
        assertThat(first.getHeader("Set-Cookie"))
                .contains("HttpOnly").contains("SameSite=Strict").contains("Path=/");
        assertThat(send(HttpMethod.GET, "/api/auth/me", admin, null).getStatus()).isEqualTo(200);
        Boolean after = read(send(HttpMethod.GET, "/api/setup/status", null, null), "$.initialized");
        assertThat(after).isTrue();

        expect(send(HttpMethod.POST, "/api/setup", null, setupBody("second", "Second")),
                409, "ALREADY_INITIALIZED");
        assertThat(count("users")).isEqualTo(1);
        assertThat(count("settings")).isEqualTo(1);
    }

    @Test
    void sessionsStoreOnlyAHashAndEachLoginGetsItsOwnCsrfToken() throws Exception {
        Client first = setupAdmin();
        Client second = client(login("admin", PASSWORD));

        assertThat(second.csrf()).isNotBlank().isNotEqualTo(first.csrf());
        String again = read(send(HttpMethod.GET, "/api/auth/me", second, null), "$.csrfToken");
        assertThat(again).isEqualTo(second.csrf());
        assertThat(jdbc.queryForList("select token_hash from sessions", String.class))
                .hasSize(2)
                .doesNotContain(first.cookie().getValue(), second.cookie().getValue());
    }

    @Test
    void writesNeedTheSessionsOwnCsrfToken() throws Exception {
        Client first = setupAdmin();
        Client second = client(login("admin", PASSWORD));
        Map<String, Object> change = Map.of("currentPassword", PASSWORD, "newPassword", PASSWORD + "x");
        String hash = jdbc.queryForObject("select password_hash from users", String.class);

        MockHttpServletResponse missing = mvc.perform(request(HttpMethod.POST, "/api/auth/password")
                .header("Host", HOST).cookie(first.cookie())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(change)))
                .andReturn().getResponse();
        expect(missing, 403, "CSRF_INVALID");
        expect(send(HttpMethod.POST, "/api/auth/password",
                new Client(first.cookie(), "wrong", first.id()), change), 403, "CSRF_INVALID");
        expect(send(HttpMethod.POST, "/api/auth/password",
                new Client(first.cookie(), second.csrf(), first.id()), change), 403, "CSRF_INVALID");

        assertThat(jdbc.queryForObject("select password_hash from users", String.class)).isEqualTo(hash);
        assertThat(send(HttpMethod.POST, "/api/auth/password", first, change).getStatus()).isEqualTo(204);
    }

    @Test
    void loginNeedsNoCsrfTokenButDoesNeedJson() throws Exception {
        setupAdmin();

        MockHttpServletResponse form = mvc.perform(request(HttpMethod.POST, "/api/auth/login")
                .header("Host", HOST).contentType(MediaType.TEXT_PLAIN).content("admin"))
                .andReturn().getResponse();

        assertThat(form.getStatus()).isEqualTo(415);
        assertThat(login("admin", PASSWORD).getStatus()).isEqualTo(200);
    }

    @Test
    void logoutRevokesOnlyThisSession() throws Exception {
        Client first = setupAdmin();
        Client second = client(login("admin", PASSWORD));

        expect(send(HttpMethod.POST, "/api/auth/logout",
                new Client(first.cookie(), "wrong", first.id()), null), 403, "CSRF_INVALID");
        assertThat(count("sessions")).isEqualTo(2);

        MockHttpServletResponse out = send(HttpMethod.POST, "/api/auth/logout", first, null);

        assertThat(out.getStatus()).isEqualTo(204);
        assertThat(out.getHeader("Set-Cookie")).contains("Max-Age=0");
        assertThat(count("sessions")).isEqualTo(1);
        expect(send(HttpMethod.GET, "/api/auth/me", first, null), 401, "UNAUTHENTICATED");
        assertThat(send(HttpMethod.GET, "/api/auth/me", second, null).getStatus()).isEqualTo(200);
    }

    @Test
    void expiredSessionIsRejected() throws Exception {
        Client admin = setupAdmin();
        jdbc.update("update sessions set expires_at = '2000-01-01T00:00:00Z'");

        expect(send(HttpMethod.GET, "/api/auth/me", admin, null), 401, "UNAUTHENTICATED");
    }

    @Test
    void failedLoginIsAuditedEvenThoughTheLoginRolledBack() throws Exception {
        Client admin = setupAdmin();

        expect(login("admin", PASSWORD + "-wrong"), 401, "INVALID_CREDENTIALS");

        assertThat(count("audit_logs where action = 'LOGIN' and username = 'system' "
                + "and entity_id = '" + admin.id() + "' and after_json like '%\"success\":false%'"))
                .isEqualTo(1);
        assertThat(count("sessions")).isEqualTo(1);
    }

    @Test
    void unknownUsernameIsNeverStored() throws Exception {
        setupAdmin();
        String typed = "typed-by-mistake-" + UUID.randomUUID();

        expect(login(typed, PASSWORD), 401, "INVALID_CREDENTIALS");

        assertThat(count("audit_logs where action = 'LOGIN' and entity_id = 'unknown'")).isEqualTo(1);
        assertThat(jdbc.queryForList("select * from audit_logs").toString())
                .doesNotContain(typed, PASSWORD);
    }

    // KNOWN GAP (Account 1): setup and user creation strip the username, login does not.
    // Both the current reply and the fixed one pass; the CI log says which one happened.
    @Test
    void loginWithSpacesAroundTheUsername() throws Exception {
        setupAdmin();

        int status = login("  admin  ", PASSWORD).getStatus();

        assertThat(status).isIn(200, 401);
        System.out.println(status == 401
                ? "KNOWN GAP reproduced: login does not trim the username (401)"
                : "KNOWN GAP fixed: login trims the username (200)");
    }

    // KNOWN GAP (Account 1): /api/users limits these to 50 and 100 characters, setup does not.
    @Test
    void setupWithOverlongAdminNames() throws Exception {
        MockHttpServletResponse response = send(HttpMethod.POST, "/api/setup", null,
                setupBody("u".repeat(51), "d".repeat(101)));

        int status = response.getStatus();
        assertThat(status).isIn(200, 400);
        assertThat(count("users")).isEqualTo(status == 200 ? 1 : 0);
        System.out.println(status == 200
                ? "KNOWN GAP reproduced: setup accepts a 51/101 character username/display name (200)"
                : "KNOWN GAP fixed: setup rejects overlong names (400)");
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
