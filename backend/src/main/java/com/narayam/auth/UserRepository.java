package com.narayam.auth;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Integer> {

    /** The username column is COLLATE NOCASE. */
    Optional<User> findByUsername(String username);

    long countByRoleAndActiveTrue(Role role);

    /** Inserts only while the table is empty, in one statement. Returns rows added. */
    @Modifying
    @Query(value = """
            INSERT INTO users (username, password_hash, display_name, role, active, created_at, updated_at, version)
            SELECT :username, :hash, :displayName, 'ADMIN', 1, :now, :now, 0
            WHERE NOT EXISTS (SELECT 1 FROM users)
            """, nativeQuery = true)
    int insertFirstAdmin(@Param("username") String username, @Param("hash") String hash,
            @Param("displayName") String displayName, @Param("now") String now);
}
