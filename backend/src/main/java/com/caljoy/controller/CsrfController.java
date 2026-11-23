package com.caljoy.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// The SPA calls this before its first POST (login included) and after login or
// logout, which both clear the token. Reading the token is what makes Spring
// write the XSRF-TOKEN cookie; the SPA then sends it back as X-XSRF-TOKEN.
@RestController
public class CsrfController {

    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(CsrfToken token) {
        token.getToken();
        return ResponseEntity.noContent().build();
    }
}
