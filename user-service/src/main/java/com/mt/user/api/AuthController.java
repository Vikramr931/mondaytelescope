// package com.mt.user.api;

// import com.mt.user.api.AuthDtos.*;
// import com.mt.user.domain.User;
// import com.mt.user.service.AuthService;
// import com.mt.user.service.TokenService;
// import jakarta.validation.Valid;
// import org.springframework.http.ResponseEntity;
// import org.springframework.web.bind.annotation.*;

// import java.net.URI;

// @RestController
// @RequestMapping("/auth")
// public class AuthController {

//     private final AuthService service;

//     public AuthController(AuthService service) {
//         this.service = service;
//     }

//     @PostMapping("/register")
//     public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
//         User user = service.register(request.email(), request.password());
//         return ResponseEntity.created(URI.create("/users/" + user.getId()))
//                 .body(new UserResponse(user.getId(), user.getEmail(), user.getRole().name()));
//     }

//     @PostMapping("/login")
//     public TokenResponse login(@Valid @RequestBody LoginRequest request) {
//         TokenService.IssuedToken token = service.login(request.email(), request.password());
//         return new TokenResponse(token.value(), "Bearer", token.expiresInSeconds());
//     }
// }

package com.mt.user.api;

import com.mt.user.api.AuthDtos.*;
import com.mt.user.domain.User;
import com.mt.user.service.AuthService;
import com.mt.user.service.TokenService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        log.debug("[CONTROLLER] POST /auth/register: JSON was parsed and passed validation, calling AuthService");
        User user = service.register(request.email(), request.password());
        log.debug("[CONTROLLER] Registration done, replying 201 with id={}", user.getId());
        return ResponseEntity.created(URI.create("/users/" + user.getId()))
                .body(new UserResponse(user.getId(), user.getEmail(), user.getRole().name()));
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        log.debug("[CONTROLLER] POST /auth/login: JSON was parsed and passed validation, calling AuthService");
        TokenService.IssuedToken token = service.login(request.email(), request.password());
        log.debug("[CONTROLLER] Login done, replying 200 with a Bearer token (expires in {} s)", token.expiresInSeconds());
        return new TokenResponse(token.value(), "Bearer", token.expiresInSeconds());
    }
}