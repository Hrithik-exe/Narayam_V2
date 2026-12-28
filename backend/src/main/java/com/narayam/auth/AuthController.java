package com.narayam.auth;

import com.narayam.audit.AuditLog;
import com.narayam.audit.AuditService;
import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    record Credentials(@NotBlank String username, @NotBlank String password) {
    }

    record PasswordChange(@NotBlank String currentPassword, @NotBlank String newPassword) {
    }

    record Me(Integer id, String username, String displayName, Role role, String csrfToken) {
        static Me of(AuthService.Principal p) {
            return new Me(p.id(), p.username(), p.displayName(), p.role(), p.csrfToken());
        }
    }

    private final AuthService auth;

    private final UserRepository users;
    private final AuditService audit;
    private final TransactionTemplate transaction;

    public AuthController(AuthService auth, UserRepository users, AuditService audit,
            TransactionTemplate transaction) {
        this.auth = auth;
        this.users = users;
        this.audit = audit;
        this.transaction = transaction;
    }

    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Me> login(@Valid @RequestBody Credentials body) {
        AuthService.Login login;
        try {
            login = transaction.execute(tx -> {
                AuthService.Login result = auth.login(body.username(), body.password());
                record(result.principal(), AuditLog.Action.LOGIN, result.principal().id(),
                        Map.of("success", true));
                return result;
            });
        } catch (ApiException e) {
            if (e.code() == ErrorCode.INVALID_CREDENTIALS) {
                // The login transaction has rolled back, so this commits on its own.
                recordFailedLogin(body.username());
            }
            throw e;
        }
        return loggedIn(login);
    }

    /** Text that matches no account is not stored: it may be a password typed in the wrong box. */
    private void recordFailedLogin(String username) {
        String entityId = users.findByUsername(username).map(u -> String.valueOf(u.getId())).orElse("unknown");
        audit.record(null, AuditLog.Action.LOGIN, AuditLog.EntityType.USER, entityId,
                null, Map.of("success", false), null);
    }

    private void record(AuthService.Principal actor, AuditLog.Action action, Integer userId, Object after) {
        audit.record(actor, action, AuditLog.EntityType.USER, String.valueOf(userId), null, after, null);
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@AuthenticationPrincipal AuthService.Principal principal) {
        Objects.requireNonNull(principal);
        transaction.executeWithoutResult(tx -> {
            auth.logout(principal);
            record(principal, AuditLog.Action.LOGOUT, principal.id(), null);
        });
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("").maxAge(0).build().toString())
                .build();
    }

    @GetMapping("/me")
    Me me(@AuthenticationPrincipal AuthService.Principal principal) {
        return Me.of(principal);
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void password(@AuthenticationPrincipal AuthService.Principal principal,
            @Valid @RequestBody PasswordChange body) {
        transaction.executeWithoutResult(tx -> {
            auth.changePassword(principal, body.currentPassword(), body.newPassword());
            record(principal, AuditLog.Action.PASSWORD_CHANGE, principal.id(), null);
        });
    }

    static ResponseEntity<Me> loggedIn(AuthService.Login login) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(login.token()).build().toString())
                .body(Me.of(login.principal()));
    }

    /** No Secure flag: the app is served over loopback HTTP. */
    private static ResponseCookie.ResponseCookieBuilder cookie(String value) {
        return ResponseCookie.from(AuthService.SESSION_COOKIE, value)
                .httpOnly(true)
                .sameSite("Strict")
                .path("/");
    }
}
