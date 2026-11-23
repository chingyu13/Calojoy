package com.caljoy.dto;

import com.caljoy.model.enums.FriendshipStatus;

import jakarta.validation.constraints.NotNull;

public record FriendshipDecisionRequest(
    @NotNull
    FriendshipStatus status
) {
}
