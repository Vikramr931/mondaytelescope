package com.mt.order.api;

import com.mt.order.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler({SkuNotFoundException.class, CartItemNotFoundException.class, OrderNotFoundException.class})
    public ProblemDetail notFound(RuntimeException e) {
        log.warn("[ERROR HANDLER] {} -> HTTP 404", e.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({CartFullException.class, EmptyCartException.class, ItemsUnavailableException.class})
    public ProblemDetail conflict(RuntimeException e) {
        log.warn("[ERROR HANDLER] {} -> HTTP 409", e.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(CatalogUnavailableException.class)
    public ProblemDetail catalogDown(CatalogUnavailableException e) {
        log.warn("[ERROR HANDLER] {} -> HTTP 503", e.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }
}