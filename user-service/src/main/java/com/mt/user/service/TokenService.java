// package com.mt.user.service;

// import com.mt.user.domain.User;
// import org.springframework.beans.factory.annotation.Value;
// import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
// import org.springframework.security.oauth2.jwt.JwsHeader;
// import org.springframework.security.oauth2.jwt.JwtClaimsSet;
// import org.springframework.security.oauth2.jwt.JwtEncoder;
// import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
// import org.springframework.stereotype.Service;

// import java.time.Duration;
// import java.time.Instant;
// import java.util.List;

// @Service
// public class  TokenService {

//     public record IssuedToken(String value, long expiresInSeconds) {}

//     private final JwtEncoder encoder;
//     private final String issuer;
//     private final Duration ttl;

//     public TokenService(JwtEncoder encoder,
//                         @Value("${mt.jwt.issuer}") String issuer,
//                         @Value("${mt.jwt.ttl-minutes}") long ttlMinutes) {
//         this.encoder = encoder;
//         this.issuer = issuer;
//         this.ttl = Duration.ofMinutes(ttlMinutes);
//     }

//     public IssuedToken issue(User user) {
//         Instant now = Instant.now();
//         JwtClaimsSet claims = JwtClaimsSet.builder()
//                 .issuer(issuer)
//                 .subject(user.getId().toString())
//                 .issuedAt(now)
//                 .expiresAt(now.plus(ttl))
//                 .claim("roles", List.of("ROLE_" + user.getRole().name()))
//                 .build();
//         JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
//         String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
//         return new IssuedToken(token, ttl.toSeconds());
//     }
// }



package com.mt.user.service;

import com.mt.user.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

@Service
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);

    public record IssuedToken(String value, long expiresInSeconds) {}

    private final JwtEncoder encoder;
    private final String issuer;
    private final Duration ttl;

    public TokenService(JwtEncoder encoder,
                        @Value("${mt.jwt.issuer}") String issuer,
                        @Value("${mt.jwt.ttl-minutes}") long ttlMinutes) {
        this.encoder = encoder;
        this.issuer = issuer;
        this.ttl = Duration.ofMinutes(ttlMinutes);
        log.info("TokenService created: issuer='{}', token lifetime={} minutes", issuer, ttlMinutes);
    }

    public IssuedToken issue(User user) {
        log.debug("[TOKEN 1/4] Building the claims for userId={}", user.getId());
        Instant now = Instant.now();
        Instant expiresAt = now.plus(ttl);
        List<String> roles = List.of("ROLE_" + user.getRole().name());

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("roles", roles)
                .build();
        log.debug("[TOKEN 2/4] Claims: iss='{}', sub='{}', iat={}, exp={} (valid for {} minutes), roles={}",
                issuer, user.getId(), now.getEpochSecond(), expiresAt.getEpochSecond(), ttl.toMinutes(), roles);

        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        log.debug("[TOKEN 3/4] Signing with RS256: SHA-256 hash of 'header.payload', then RSA with the PRIVATE key");
        long start = System.nanoTime();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        log.debug("[TOKEN 3/4] Signed in {} ms. The token is {} characters long",
                (System.nanoTime() - start) / 1_000_000, token.length());

        logTokenParts(token);
        log.debug("[TOKEN 4/4] Returning the token to AuthService (expiresInSeconds={})", ttl.toSeconds());
        return new IssuedToken(token, ttl.toSeconds());
    }

    // LEARNING LOG: shows what is inside the token. Header and payload are only base64url text,
    // not encrypted, so anyone holding the token can read them. The signature is not printed.
    private void logTokenParts(String token) {
        if (!log.isDebugEnabled()) {
            return;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            log.debug("[TOKEN] Unexpected token format: {} parts", parts.length);
            return;
        }
        Base64.Decoder decoder = Base64.getUrlDecoder();
        log.debug("[TOKEN] part 1 (header,  base64url-decoded): {}",
                new String(decoder.decode(parts[0]), StandardCharsets.UTF_8));
        log.debug("[TOKEN] part 2 (payload, base64url-decoded): {}",
                new String(decoder.decode(parts[1]), StandardCharsets.UTF_8));
        log.debug("[TOKEN] part 3 (signature): {} characters, not decoded and not printed", parts[2].length());
    }
}