package com.mt.inventory.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.util.HexFormat;

@Configuration
public class JwtConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);

    @Bean
    JwtDecoder jwtDecoder(@Value("${mt.jwt.public-key-path}") String publicKeyPath,
                          @Value("${mt.jwt.issuer}") String issuer) throws IOException {
        log.info("[KEYS 1/3] Building the JWT decoder. Public key file: {}", publicKeyPath);
        try (InputStream in = Files.newInputStream(Path.of(publicKeyPath))) {
            RSAPublicKey key = RsaKeyConverters.x509().convert(in);
            log.debug("[KEYS 2/3] Public key parsed: size={} bits, fingerprint(first 16 hex of SHA-256)={}. "
                    + "Compare it with the fingerprint user-service printed at startup: they must match.",
                    key.getModulus().bitLength(), fingerprint(key));

            NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(key).build();   // RS256 by default
            // Default validators: signature is checked by the decoder, then 'exp' and 'nbf' (with 60 s of
            // clock-skew leeway), plus our own check that 'iss' equals our issuer.
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
            log.info("[KEYS 3/3] JWT decoder is ready. It verifies RS256 signatures, expiry and issuer='{}'. "
                    + "It holds only the PUBLIC key, so this service can never create a token.", issuer);
            return decoder;
        } catch (NoSuchFileException e) {
            log.error("[KEYS FAILED] Public key file not found: {}", e.getFile());
            throw new IllegalStateException("Public key not found at " + publicKeyPath
                    + ". Generate the key pair first, or set MT_PUBLIC_KEY.", e);
        }
    }

    private static String fingerprint(RSAPublicKey key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
            return HexFormat.of().formatHex(digest).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            return "unavailable";
        }
    }
}