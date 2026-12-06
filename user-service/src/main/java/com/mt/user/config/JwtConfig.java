// package com.mt.user.config;

// import com.nimbusds.jose.jwk.JWKSet;
// import com.nimbusds.jose.jwk.RSAKey;
// import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
// import com.nimbusds.jose.jwk.source.JWKSource;
// import com.nimbusds.jose.proc.SecurityContext;
// import org.springframework.beans.factory.annotation.Value;
// import org.springframework.context.annotation.Bean;
// import org.springframework.context.annotation.Configuration;
// import org.springframework.security.converter.RsaKeyConverters;
// import org.springframework.security.oauth2.jwt.JwtEncoder;
// import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

// import java.io.IOException;
// import java.io.InputStream;
// import java.nio.file.Files;
// import java.nio.file.NoSuchFileException;
// import java.nio.file.Path;
// import java.security.interfaces.RSAPrivateKey;
// import java.security.interfaces.RSAPublicKey;

// @Configuration
// public class JwtConfig {

//     @Bean
//     JwtEncoder jwtEncoder(@Value("${mt.jwt.keys-dir}") String keysDir) throws IOException {
//         Path dir = Path.of(keysDir);
//         try (InputStream priv = Files.newInputStream(dir.resolve("private.pem"));
//              InputStream pub = Files.newInputStream(dir.resolve("public.pem"))) {
//             RSAPrivateKey privateKey = RsaKeyConverters.pkcs8().convert(priv);
//             RSAPublicKey publicKey = RsaKeyConverters.x509().convert(pub);
//             RSAKey rsaKey = new RSAKey.Builder(publicKey)
//                     .privateKey(privateKey)
//                     .keyID("mt-key-1")
//                     .build();
//             JWKSource<SecurityContext> jwks = new ImmutableJWKSet<>(new JWKSet(rsaKey));
//             return new NimbusJwtEncoder(jwks);
//         } catch (NoSuchFileException e) {
//             throw new IllegalStateException("JWT key files not found in " + dir
//                     + ". Generate them with the openssl commands, or set MT_KEYS_DIR.", e);
//         }
//     }
// }



package com.mt.user.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.HexFormat;

@Configuration
public class JwtConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);

    @Bean
    JwtEncoder jwtEncoder(@Value("${mt.jwt.keys-dir}") String keysDir) throws IOException {
        log.info("[KEYS 1/5] Building the JWT encoder. Looking for key files in: {}", keysDir);
        Path dir = Path.of(keysDir);
        try (InputStream priv = Files.newInputStream(dir.resolve("private.pem"));
             InputStream pub = Files.newInputStream(dir.resolve("public.pem"))) {
            log.debug("[KEYS 2/5] Opened private.pem and public.pem");

            RSAPrivateKey privateKey = RsaKeyConverters.pkcs8().convert(priv);
            log.debug("[KEYS 3/5] Private key parsed: algorithm={}, format={}, size={} bits (key bytes are never logged)",
                    privateKey.getAlgorithm(), privateKey.getFormat(), privateKey.getModulus().bitLength());

            RSAPublicKey publicKey = RsaKeyConverters.x509().convert(pub);
            log.debug("[KEYS 3/5] Public key parsed: size={} bits, publicExponent={}, fingerprint(first 16 hex of SHA-256)={}",
                    publicKey.getModulus().bitLength(), publicKey.getPublicExponent(), fingerprint(publicKey));

            RSAKey rsaKey = new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyID("mt-key-1")
                    .build();
            log.debug("[KEYS 4/5] Bundled both keys as a JWK with keyId='mt-key-1'. "
                    + "That id is written into the 'kid' field of every token header.");

            JWKSource<SecurityContext> jwks = new ImmutableJWKSet<>(new JWKSet(rsaKey));
            JwtEncoder encoder = new NimbusJwtEncoder(jwks);
            log.info("[KEYS 5/5] JWT encoder is ready. Tokens will be signed with RS256.");
            return encoder;
        } catch (NoSuchFileException e) {
            log.error("[KEYS FAILED] Key file not found: {}", e.getFile());
            throw new IllegalStateException("JWT key files not found in " + dir
                    + ". Generate them with the openssl commands, or set MT_KEYS_DIR.", e);
        }
    }

    // The fingerprint lets you recognise a key (for example, to confirm another service uses the same
    // public key) without printing any key material.
    private static String fingerprint(RSAPublicKey key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getEncoded());
            return HexFormat.of().formatHex(digest).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            return "unavailable";
        }
    }
}