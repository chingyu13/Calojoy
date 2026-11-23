package com.caljoy.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.caljoy.dto.FriendActivityResponse;
import com.caljoy.dto.FriendshipCreateRequest;
import com.caljoy.dto.FriendshipDecisionRequest;
import com.caljoy.dto.FriendshipResponse;
import com.caljoy.model.User;
import com.caljoy.service.FriendshipService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/friendships")
public class FriendshipController {

    private final FriendshipService friendshipService;

    public FriendshipController(FriendshipService friendshipService) {
        this.friendshipService = friendshipService;
    }

    @GetMapping
    public List<FriendshipResponse> getFriendships(
            @AuthenticationPrincipal User user) {
        return friendshipService.getFriendships(user.getId());
    }

    // Accepted friends' activities from the last 7 days, newest first
    @GetMapping("/activity")
    public List<FriendActivityResponse> getFriendActivity(
            @AuthenticationPrincipal User user) {
        return friendshipService.getFriendActivity(user.getId());
    }

    @PostMapping
    public FriendshipResponse createFriendRequest(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody FriendshipCreateRequest request) {
        return friendshipService.createFriendRequest(user.getId(), request);
    }

    @PostMapping("/{id}/response")
    public FriendshipResponse respondToFriendRequest(
            @AuthenticationPrincipal User user,
            @PathVariable Long id,
            @Valid @RequestBody FriendshipDecisionRequest request) {
        return friendshipService.respondToFriendRequest(
            user.getId(),
            id,
            request
        );
    }
}
