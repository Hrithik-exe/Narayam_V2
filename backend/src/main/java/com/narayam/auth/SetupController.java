package com.narayam.auth;

import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import com.narayam.common.InstantStringConverter;
import com.narayam.settings.Settings;
import com.narayam.settings.SettingsRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** First-run wizard: temple profile and first ADMIN, only while there are no users. */
@RestController
@RequestMapping("/api/setup")
public class SetupController {

    record Status(boolean initialized) {
    }

    record SetupRequest(@NotBlank String templeNameEn, @NotBlank String templeNameMl,
            String addressEn, String addressMl, String phone,
            @NotBlank String adminUsername, @NotBlank String adminDisplayName,
            @NotBlank String adminPassword) {
    }

    private final UserRepository users;
    private final SettingsRepository settings;
    private final AuthService auth;
    private final TransactionTemplate transaction;

    public SetupController(UserRepository users, SettingsRepository settings, AuthService auth,
            TransactionTemplate transaction) {
        this.users = users;
        this.settings = settings;
        this.auth = auth;
        this.transaction = transaction;
    }

    @GetMapping("/status")
    Status status() {
        return new Status(users.count() > 0);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AuthController.Me> setup(@Valid @RequestBody SetupRequest body) {
        String hash = auth.hashPassword(body.adminPassword());
        String username = body.adminUsername().strip();
        Instant now = Instant.now();
        transaction.executeWithoutResult(tx -> {
            int added = users.insertFirstAdmin(username, hash, body.adminDisplayName().strip(),
                    new InstantStringConverter().convertToDatabaseColumn(now));
            if (added != 1) {
                throw new ApiException(ErrorCode.ALREADY_INITIALIZED);
            }
            settings.save(Settings.initial(body.templeNameEn().strip(), body.templeNameMl().strip(),
                    body.addressEn(), body.addressMl(), body.phone(), now));
        });
        return AuthController.loggedIn(auth.login(username, body.adminPassword()));
    }
}
