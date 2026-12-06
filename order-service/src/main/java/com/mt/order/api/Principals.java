package com.mt.order.api;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

final class Principals {
    private Principals() {}

    // The customer id always comes from the verified token, never from the URL, a header or the body.
    static UUID customerId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}