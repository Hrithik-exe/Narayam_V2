package com.narayam.auth;

import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    public static final String SESSION_COOKIE = "NARAYAM_SESSION";
    private static final Duration SESSION_LIFETIME = Duration.ofHours(12);
    private static final Duration TOUCH_INTERVAL = Duration.ofMinutes(5);

    /** The logged-in user. Controllers read it with @AuthenticationPrincipal. */
    public record Principal(Integer id, String username, String displayName, Role role,
            String csrfToken, String tokenHash) implements java.security.Principal {
        @Override
        public String getName() {
            return username;
        }
    }

    public record Login(String token, Principal principal) {
    }

    private final UserRepository users;
    private final SessionRepository sessions;
    private final PasswordEncoder encoder;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    public AuthService(UserRepository users, SessionRepository sessions, PasswordEncoder encoder) {
        this.users = users;
        this.sessions = sessions;
        this.encoder = encoder;
        this.dummyHash = encoder.encode(randomToken());
    }

    @Transactional
    public Login login(String username, String password) {
        Optional<User> found = users.findByUsername(username);
        // Always run BCrypt so unknown usernames take as long as wrong passwords
        boolean matches = fitsBcrypt(password)
                && encoder.matches(password, found.map(User::getPasswordHash).orElse(dummyHash));
        if (!matches || found.isEmpty() || !found.get().isActive()) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }
        Instant now = Instant.now();
        sessions.deleteByExpiresAtBefore(now);
        String token = randomToken();
        Session session = sessions.save(new Session(sha256(token), found.get().getId(), randomToken(),
                now, now.plus(SESSION_LIFETIME)));
        return new Login(token, principal(found.get(), session.getCsrfToken(), sha256(token)));
    }

    @Transactional
    public Optional<Principal> authenticate(String token) {
        String hash = sha256(token);
        Instant now = Instant.now();
        return sessions.findById(hash)
                .filter(s -> s.getExpiresAt().isAfter(now))
                .flatMap(s -> users.findById(s.getUserId())
                        .filter(User::isActive)
                        .map(u -> {
                            if (s.getLastSeenAt().plus(TOUCH_INTERVAL).isBefore(now)) {
                                s.touch(now);
                            }
                            return principal(u, s.getCsrfToken(), hash);
                        }));
    }

    @Transactional
    public void logout(Principal principal) {
        sessions.deleteById(principal.tokenHash());
    }

    /** Also signs out the user's other sessions. */
    @Transactional
    public void changePassword(Principal principal, String currentPassword, String newPassword) {
        User user = users.findById(principal.id())
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED));
        if (!fitsBcrypt(currentPassword) || !encoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }
        user.changePassword(hashPassword(newPassword), Instant.now());
        sessions.deleteByUserIdAndTokenHashNot(user.getId(), principal.tokenHash());
    }

    /** Enforces 8-72 bytes (the BCrypt limit) and hashes. */
    public String hashPassword(String password) {
        if (password.length() < 8 || !fitsBcrypt(password)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        return encoder.encode(password);
    }

    private static boolean fitsBcrypt(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private static Principal principal(User u, String csrfToken, String tokenHash) {
        return new Principal(u.getId(), u.getUsername(), u.getDisplayName(), u.getRole(), csrfToken, tokenHash);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
