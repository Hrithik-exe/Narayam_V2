package com.narayam.auth;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionRepository extends JpaRepository<Session, String> {

    void deleteByExpiresAtBefore(Instant cutoff);

    void deleteByUserIdAndTokenHashNot(Integer userId, String keepTokenHash);
}
