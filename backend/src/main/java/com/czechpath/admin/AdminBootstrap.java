package com.czechpath.admin;

import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Makes one already-registered, email-verified account an admin, named by configuration. */
@Component
public class AdminBootstrap {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private final JdbcTemplate jdbc;
    private final String email;

    public AdminBootstrap(JdbcTemplate jdbc, @Value("${czechpath.admin-email:}") String email) {
        this.jdbc = jdbc;
        this.email = email.trim().toLowerCase(Locale.ROOT);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void grantConfiguredAdmin() {
        if (email.isEmpty()) {
            return;
        }
        int added = jdbc.update("""
                INSERT IGNORE INTO user_roles (user_id,role_id)
                SELECT u.id,r.id FROM users u CROSS JOIN roles r
                WHERE u.email=? AND u.email_verified=TRUE AND r.name='ROLE_ADMIN'
                """, email);
        if (added > 0) {
            log.info("Granted the configured account the admin role. It applies from the next sign-in.");
        }
    }
}
