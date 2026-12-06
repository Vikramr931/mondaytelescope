// package com.mt.user.api;

// import com.mt.user.service.DuplicateEmailException;
// import com.mt.user.service.InvalidCredentialsException;
// import org.springframework.dao.DataIntegrityViolationException;
// import org.springframework.http.HttpStatus;
// import org.springframework.http.ProblemDetail;
// import org.springframework.web.bind.annotation.ExceptionHandler;
// import org.springframework.web.bind.annotation.RestControllerAdvice;

// @RestControllerAdvice
// public class ApiExceptionHandler {

//     @ExceptionHandler({DuplicateEmailException.class, DataIntegrityViolationException.class})
//     public ProblemDetail conflict(RuntimeException e) {
//         return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
//                 "An account with this email already exists");
//     }

//     @ExceptionHandler(InvalidCredentialsException.class)
//     public ProblemDetail unauthorized(InvalidCredentialsException e) {
//         return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
//     }
// }


package com.mt.user.api;

import com.mt.user.service.DuplicateEmailException;
import com.mt.user.service.InvalidCredentialsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler({DuplicateEmailException.class, DataIntegrityViolationException.class})
    public ProblemDetail conflict(RuntimeException e) {
        log.warn("[ERROR HANDLER] {} -> HTTP 409", e.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "An account with this email already exists");
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ProblemDetail unauthorized(InvalidCredentialsException e) {
        log.warn("[ERROR HANDLER] {} -> HTTP 401", e.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }
}