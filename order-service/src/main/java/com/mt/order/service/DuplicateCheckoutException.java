package com.mt.order.service;

// Internal signal, never shown to a client: another request with the same Idempotency-Key won.
// Throwing it inside the transaction rolls back the order we had started to build.
class DuplicateCheckoutException extends RuntimeException {
    DuplicateCheckoutException() {
        super("Idempotency key already claimed");
    }
}