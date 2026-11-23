package com.caljoy.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.caljoy.dto.StreakChallengeRequest;
import com.caljoy.dto.StreakChallengeResponse;
import com.caljoy.model.User;
import com.caljoy.service.StreakChallengeService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/streak-challenge")
public class StreakChallengeController {

    private final StreakChallengeService streakChallengeService;

    public StreakChallengeController(
            StreakChallengeService streakChallengeService) {

        this.streakChallengeService = streakChallengeService;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StreakChallengeResponse createStreakChallenge(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody StreakChallengeRequest request) {

        return StreakChallengeResponse.from(
            streakChallengeService.newStreak(
                user.getId(),
                request.appStreakTarget()
            )
        );
    }

    @GetMapping
    public StreakChallengeResponse getStreakChallenge(
            @AuthenticationPrincipal User user) {

        var streakChallenge =
            streakChallengeService.getStreakChallenge(user.getId());

        return streakChallenge == null
            ? null
            : StreakChallengeResponse.from(streakChallenge);
    }

    @GetMapping("/history")
    public List<StreakChallengeResponse> getStreakChallenges(
            @AuthenticationPrincipal User user) {

        return streakChallengeService
            .getStreakChallenges(user.getId())
            .stream()
            .map(StreakChallengeResponse::from)
            .toList();
    }
    }
