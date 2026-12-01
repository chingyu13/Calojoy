package com.caljoy.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.FoodEstimateRequest;
import com.caljoy.dto.FoodEstimateResponse;
import com.caljoy.service.FoodAiService;

import jakarta.validation.Valid;

/** HTTP entry points under /food/*. Business logic lives in FoodAiService. */
@RestController
@RequestMapping("/food")
public class FoodController {

    private final FoodAiService foodAiService;

    public FoodController(FoodAiService foodAiService) {
        this.foodAiService = foodAiService;
    }

    /** Lightweight health probe for the host and load balancers. */
    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "ok");
    }

    /** Text calorie estimate: JSON body with food names and amounts. */
    @PostMapping("/calories")
    public FoodEstimateResponse estimateCalories(@Valid @RequestBody FoodEstimateRequest request) {
        return foodAiService.estimateCalories(request == null ? null : request.items());
    }

    /** Photo analysis: request body is raw image bytes. */
    @PostMapping("/vision")
    public FoodEstimateResponse analyseImage(@RequestBody byte[] image) {
        return foodAiService.analyseImage(image);
    }

    /** Keep the frontend contract: {@code {"error": "..."}}. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handle(ResponseStatusException error) {
        HttpStatus status = HttpStatus.resolve(error.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String message = error.getReason() == null || error.getReason().isBlank()
            ? "Request failed."
            : error.getReason();
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
