package com.narayam.settings;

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

/** The public branding endpoints. Every test gets a fresh database and real commits. */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BrandingTest {

    static {
        // Initialising the shared base points Logback at its temporary directory, so no log
        // lands in the repo and no log file is held open inside this class's @TempDir.
        try {
            Class.forName("com.narayam.support.SqliteTestBase", true, BrandingTest.class.getClassLoader());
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

    private static final String BRANDING = "/api/public/branding";
    private static final String LOGO = "/api/public/branding/logo";

    @Test
    void nothingIsServedBeforeSetup() throws Exception {
        expect(send(HttpMethod.GET, BRANDING, null, null), 404, "NOT_FOUND");
        expect(send(HttpMethod.GET, LOGO, null, null), 404, "NOT_FOUND");
    }

    @Test
    void exposesExactlyThreeFields() throws Exception {
        setupAdmin();
        jdbc.update("update settings set address_en = 'private-address', phone = 'private-phone', "
                + "upi_id = 'dummy@invalid', upi_payee_name = 'private-payee', "
                + "printer_host = 'private-host', printer_name = 'private-printer'");

        MockHttpServletResponse response = send(HttpMethod.GET, BRANDING, null, null);

        assertThat(response.getStatus()).isEqualTo(200);
        Map<String, Object> body = read(response, "$");
        assertThat(body).containsOnlyKeys("templeNameEn", "templeNameMl", "hasLogo")
                .containsEntry("templeNameEn", "Test Temple")
                .containsEntry("templeNameMl", "പരീക്ഷണം")
                .containsEntry("hasLogo", false);
        expect(send(HttpMethod.GET, LOGO, null, null), 404, "NOT_FOUND");
    }

    @Test
    void pngJpegAndWebpAreServedWithTheTypeOfTheirBytes() throws Exception {
        setupAdmin();

        assertServed(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0}, "image/png");
        assertServed(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}, "image/jpeg");
        assertServed("RIFF0000WEBPVP8 ".getBytes(StandardCharsets.US_ASCII), "image/webp");
    }

    @Test
    void anythingElseIsNeverServed() throws Exception {
        setupAdmin();
        List<byte[]> refused = List.of(
                new byte[0],
                ascii("<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>"),
                ascii("<?xml version='1.0'?><svg/>"),
                ascii("<html></html>"),
                ascii("GIF89a"),
                ascii("RIFF0000WAVEfmt "),
                new byte[] {(byte) 0x89, 'P', 'N', 'G'});

        for (byte[] logo : refused) {
            store(logo);

            expect(send(HttpMethod.GET, LOGO, null, null), 404, "NOT_FOUND");
            Boolean hasLogo = read(send(HttpMethod.GET, BRANDING, null, null), "$.hasLogo");
            assertThat(hasLogo).isFalse();
        }
    }

    @Test
    void brandingIsReadOnly() throws Exception {
        Client admin = setupAdmin();
        String before = jdbc.queryForList("select * from settings").toString();

        for (HttpMethod method : List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.DELETE)) {
            for (String path : List.of(BRANDING, LOGO)) {
                expect(send(method, path, null, null), 401, "UNAUTHENTICATED");
                expect(send(method, path, admin, null), 405, "METHOD_NOT_ALLOWED");
            }
        }

        assertThat(jdbc.queryForList("select * from settings").toString()).isEqualTo(before);
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    /** The stored label is deliberately wrong: only the bytes may decide the type. */
    private void store(byte[] logo) {
        jdbc.update("update settings set logo = ?, logo_content_type = 'image/svg+xml'", (Object) logo);
    }

    private void assertServed(byte[] logo, String type) throws Exception {
        store(logo);

        MockHttpServletResponse response = send(HttpMethod.GET, LOGO, null, null);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).isEqualTo(type);
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getContentAsByteArray()).isEqualTo(logo);
        Boolean hasLogo = read(send(HttpMethod.GET, BRANDING, null, null), "$.hasLogo");
        assertThat(hasLogo).isTrue();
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
