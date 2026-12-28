package com.narayam.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** AUDITOR may list users (API contract); only ADMIN may change them. */
@RestController
@RequestMapping("/api/users")
public class UserController {

    record NewUser(@NotBlank @Size(max = 50) String username, @NotBlank @Size(max = 100) String displayName,
            @NotNull Role role, @NotBlank String password) {
    }

    record UserUpdate(@NotBlank @Size(max = 100) String displayName, @NotNull Role role,
            @NotNull Boolean active, @NotNull Integer version) {
    }

    record PasswordReset(@NotBlank String newPassword) {
    }

    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
    List<UserService.UserView> list() {
        return users.list();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    UserService.UserView create(@AuthenticationPrincipal AuthService.Principal actor,
            @Valid @RequestBody NewUser body) {
        return users.create(actor, body.username(), body.displayName(), body.role(), body.password());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    UserService.UserView update(@AuthenticationPrincipal AuthService.Principal actor, @PathVariable Integer id,
            @Valid @RequestBody UserUpdate body) {
        return users.update(actor, id, body.displayName(), body.role(), body.active(), body.version());
    }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@AuthenticationPrincipal AuthService.Principal actor, @PathVariable Integer id,
            @Valid @RequestBody PasswordReset body) {
        users.resetPassword(actor, id, body.newPassword());
    }
}
