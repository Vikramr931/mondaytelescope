// package com.mt.user.service;

// import com.mt.user.domain.Role;
// import com.mt.user.domain.User;
// import com.mt.user.repository.UserRepository;
// import org.slf4j.Logger;
// import org.slf4j.LoggerFactory;
// import org.springframework.security.crypto.password.PasswordEncoder;
// import org.springframework.stereotype.Service;
// import org.springframework.transaction.annotation.Transactional;

// import java.util.Locale;

// @Service
// public class AuthService {

//     private static final Logger log = LoggerFactory.getLogger(AuthService.class);

//     private final UserRepository users;
//     private final PasswordEncoder passwordEncoder;
//     private final TokenService tokenService;
//     private final String dummyHash;

//     public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService) {
//         this.users = users;
//         this.passwordEncoder = passwordEncoder;
//         this.tokenService = tokenService;
//         // Used so a login for an unknown email takes as long as one for a known email.
//         this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
//     }

//     @Transactional
//     public User register(String email, String password) {
//         String normalized = normalize(email);
//         if (users.existsByEmail(normalized)) {
//             log.warn("Register rejected, email already in use");
//             throw new DuplicateEmailException();
//         }
//         // Self-registration can only ever create a CUSTOMER.
//         User saved = users.saveAndFlush(new User(normalized, passwordEncoder.encode(password), Role.CUSTOMER));
//         log.info("User registered: id={}, role={}", saved.getId(), saved.getRole());
//         return saved;
//     }

//     @Transactional
//     public User createAdminIfMissing(String email, String password) {
//         String normalized = normalize(email);
//         return users.findByEmail(normalized).orElseGet(() -> {
//             User admin = users.saveAndFlush(new User(normalized, passwordEncoder.encode(password), Role.ADMIN));
//             log.info("Admin user created: id={}", admin.getId());
//             return admin;
//         });
//     }

//     @Transactional(readOnly = true)
//     public TokenService.IssuedToken login(String email, String password) {
//         User user = users.findByEmail(normalize(email)).orElse(null);
//         if (user == null) {
//             passwordEncoder.matches(password, dummyHash);
//             log.warn("Login failed");
//             throw new InvalidCredentialsException();
//         }
//         if (!passwordEncoder.matches(password, user.getPasswordHash())) {
//             log.warn("Login failed: userId={}", user.getId());
//             throw new InvalidCredentialsException();
//         }
//         log.info("Login succeeded: userId={}, role={}", user.getId(), user.getRole());
//         return tokenService.issue(user);
//     }

//     private String normalize(String email) {
//         return email.trim().toLowerCase(Locale.ROOT);
//     }
// }



package com.mt.user.service;

import com.mt.user.domain.Role;
import com.mt.user.domain.User;
import com.mt.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        // Used so a login for an unknown email takes as long as one for a known email.
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
        log.debug("AuthService created. A dummy BCrypt hash was prepared for constant-time failed logins");
    }

    @Transactional
    public User register(String email, String password) {
        log.debug("[REGISTER 1/5] Received: rawEmail='{}', passwordLength={}", email, password.length());
        String normalized = normalize(email);
        log.debug("[REGISTER 2/5] Normalized email (trimmed, lowercase): '{}'", normalized);

        boolean exists = users.existsByEmail(normalized);
        log.debug("[REGISTER 3/5] Is this email already registered? {}", exists);
        if (exists) {
            log.warn("[REGISTER FAILED] Email already in use, the client will get HTTP 409");
            throw new DuplicateEmailException();
        }

        long start = System.nanoTime();
        String hash = passwordEncoder.encode(password);
        log.debug("[REGISTER 4/5] Password hashed with BCrypt in {} ms (hash starts with '{}' = algorithm + cost, length {})",
                (System.nanoTime() - start) / 1_000_000, hash.substring(0, 7), hash.length());

        // Self-registration can only ever create a CUSTOMER.
        User user = new User(normalized, hash, Role.CUSTOMER);
        log.debug("[REGISTER 5/5] Saving user: id={}, role={} (the role is fixed by the server, never read from the request)",
                user.getId(), user.getRole());
        User saved = users.saveAndFlush(user);
        log.info("User registered: id={}, role={}", saved.getId(), saved.getRole());
        return saved;
    }

    @Transactional
    public User createAdminIfMissing(String email, String password) {
        String normalized = normalize(email);
        log.debug("[SEED] Checking whether admin '{}' exists", normalized);
        return users.findByEmail(normalized)
                .map(existing -> {
                    log.info("[SEED] Admin already exists: id={}, nothing to do", existing.getId());
                    return existing;
                })
                .orElseGet(() -> {
                    User admin = users.saveAndFlush(new User(normalized, passwordEncoder.encode(password), Role.ADMIN));
                    log.info("[SEED] Admin user created: id={}", admin.getId());
                    return admin;
                });
    }

    @Transactional(readOnly = true)
    public TokenService.IssuedToken login(String email, String password) {
        log.debug("[LOGIN 1/6] Received: rawEmail='{}', passwordLength={}", email, password.length());
        String normalized = normalize(email);
        log.debug("[LOGIN 2/6] Normalized email (trimmed, lowercase): '{}'", normalized);

        User user = users.findByEmail(normalized).orElse(null);
        if (user == null) {
            log.debug("[LOGIN 3/6] No user has this email. Running a dummy BCrypt check anyway, "
                    + "so the response time does not reveal that the email is unknown");
            long start = System.nanoTime();
            passwordEncoder.matches(password, dummyHash);
            log.debug("[LOGIN 3/6] Dummy check took {} ms", (System.nanoTime() - start) / 1_000_000);
            log.warn("[LOGIN FAILED] Unknown email. The client gets the same HTTP 401 message as for a wrong password");
            throw new InvalidCredentialsException();
        }
        log.debug("[LOGIN 3/6] User found: id={}, role={}, stored hash format='{}'",
                user.getId(), user.getRole(), user.getPasswordHash().substring(0, 7));

        long start = System.nanoTime();
        boolean matches = passwordEncoder.matches(password, user.getPasswordHash());
        log.debug("[LOGIN 4/6] BCrypt hashed the submitted password with the salt stored inside the saved hash "
                + "and compared the two. Took {} ms, match={}", (System.nanoTime() - start) / 1_000_000, matches);
        if (!matches) {
            log.warn("[LOGIN FAILED] Wrong password for userId={}", user.getId());
            throw new InvalidCredentialsException();
        }

        log.debug("[LOGIN 5/6] Password is correct. Asking TokenService for a JWT for userId={}", user.getId());
        TokenService.IssuedToken token = tokenService.issue(user);
        log.info("[LOGIN 6/6] Login succeeded: userId={}, role={}, token valid for {} seconds",
                user.getId(), user.getRole(), token.expiresInSeconds());
        return token;
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}