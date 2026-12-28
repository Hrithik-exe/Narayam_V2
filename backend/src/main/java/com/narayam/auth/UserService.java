package com.narayam.auth;

import com.narayam.audit.AuditLog;
import com.narayam.audit.AuditService;
import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** User management. Every change and its audit row commit together. */
@Service
public class UserService {

    /** What the API and the audit log see. It has no password hash. */
    public record UserView(Integer id, String username, String displayName, Role role, boolean active,
            Integer version) {
        static UserView of(User u) {
            return new UserView(u.getId(), u.getUsername(), u.getDisplayName(), u.getRole(), u.isActive(),
                    u.getVersion());
        }
    }

    private final UserRepository users;
    private final SessionRepository sessions;
    private final AuthService auth;
    private final AuditService audit;

    public UserService(UserRepository users, SessionRepository sessions, AuthService auth, AuditService audit) {
        this.users = users;
        this.sessions = sessions;
        this.auth = auth;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<UserView> list() {
        return users.findAll(Sort.by("username")).stream().map(UserView::of).toList();
    }

    @Transactional
    public UserView create(AuthService.Principal actor, String username, String displayName, Role role,
            String password) {
        String name = username.strip();
        if (users.findByUsername(name).isPresent()) {
            throw new ApiException(ErrorCode.USERNAME_TAKEN);
        }
        User user = users.saveAndFlush(User.create(name, auth.hashPassword(password), displayName.strip(),
                role, Instant.now()));
        UserView created = UserView.of(user);
        record(actor, AuditLog.Action.CREATE, user, null, created);
        return created;
    }

    @Transactional
    public UserView update(AuthService.Principal actor, Integer id, String displayName, Role role,
            boolean active, Integer version) {
        User user = find(id);
        if (!user.getVersion().equals(version)) {
            throw new ApiException(ErrorCode.CONFLICT);
        }
        // Checked before changing the entity, so the count still includes this user
        boolean losesAdmin = user.isActive() && user.getRole() == Role.ADMIN && (!active || role != Role.ADMIN);
        if (losesAdmin && users.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new ApiException(ErrorCode.LAST_ADMIN);
        }
        if (!active && user.getId().equals(actor.id())) {
            throw new ApiException(ErrorCode.FORBIDDEN);
        }
        UserView before = UserView.of(user);
        boolean signOut = !active || role != user.getRole();
        user.update(displayName.strip(), role, active, Instant.now());
        users.saveAndFlush(user);
        if (signOut) {
            revokeSessions(user);
        }
        UserView after = UserView.of(user);
        record(actor, before.active() && !active ? AuditLog.Action.DEACTIVATE : AuditLog.Action.UPDATE,
                user, before, after);
        return after;
    }

    /** Signs the user out everywhere, including this session if an admin resets their own. */
    @Transactional
    public void resetPassword(AuthService.Principal actor, Integer id, String newPassword) {
        User user = find(id);
        user.changePassword(auth.hashPassword(newPassword), Instant.now());
        revokeSessions(user);
        record(actor, AuditLog.Action.PASSWORD_RESET, user, null, null);
    }

    private User find(Integer id) {
        return users.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private void revokeSessions(User user) {
        // A stored token hash is never empty, so this removes all of the user's sessions
        sessions.deleteByUserIdAndTokenHashNot(user.getId(), "");
    }

    private void record(AuthService.Principal actor, AuditLog.Action action, User target, Object before,
            Object after) {
        audit.record(actor, action, AuditLog.EntityType.USER, String.valueOf(target.getId()), before, after, null);
    }
}
