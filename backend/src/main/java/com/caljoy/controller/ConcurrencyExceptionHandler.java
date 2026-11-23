package com.caljoy.controller;

import java.util.Map;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// Claims and replies lock their row first, so a second simultaneous request
// waits and then sees the first one's result. If it waits too long (lock
// timeout or deadlock) the database gives up: that is a conflict, not a 500.
// Same {"error": ...} shape as FoodController/InvitationController.
@RestControllerAdvice
public class ConcurrencyExceptionHandler {

    @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<Map<String, String>> handle(ConcurrencyFailureException error) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(Map.of("error", "Someone else changed this at the same time. Please refresh and try again."));
    }
}
