package com.mt.user.config;

import com.mt.user.service.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class AdminSeeder implements ApplicationRunner {

    private final AuthService authService;
    private final String email;
    private final String password;

    public AdminSeeder(AuthService authService,
            @Value("${mt.admin.email:}") String email,
            @Value("${mt.admin.password:}") String password) {
        this.authService = authService;
        this.email = email;
        this.password = password;
    }

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class); // + imports for Logger and
                                                                                  // LoggerFactory

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            log.info("[SEED] No admin email/password configured, skipping admin seeding");
            return;
        }
        log.info("[SEED] Startup: making sure the admin account for '{}' exists", email);
        authService.createAdminIfMissing(email, password);
    }
}