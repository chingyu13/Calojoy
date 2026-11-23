package com.caljoy.dto;

import com.caljoy.model.User;

public record FriendUserResponse(
    Long userId,
    String name,
    String avatar
) {
    public FriendUserResponse(Long userId, String name) {
        this(userId, name, null);
    }

    public static FriendUserResponse from(User user) {
        return new FriendUserResponse(
            user.getId(),
            user.getName(),
            user.getAvatar()
        );
    }
}
