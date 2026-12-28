package com.narayam.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Me> login(@Valid @RequestBody Credentials body) {
        return loggedIn(auth.login(body.username(), body.password()));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@AuthenticationPrincipal AuthService.Principal principal) {
        auth.logout(Objects.requireNonNull(principal));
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
        auth.changePassword(principal, body.currentPassword(), body.newPassword());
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
