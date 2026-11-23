package com.caljoy.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record FriendshipCreateRequest(
    @NotNull
    @Positive
    Long receiverId
) {
}
