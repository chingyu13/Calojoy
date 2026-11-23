package com.caljoy.dto;

import com.caljoy.model.User;

public record UserSearchResponse(
    Long userId,
    String name,
    String avatar
) {
    public UserSearchResponse(Long userId, String name) {
        this(userId, name, null);
    }

    public static UserSearchResponse from(User user) {
        // The Add Friend flow exposes only the public identity fields it needs.
        return new UserSearchResponse(
            user.getId(),
            user.getName(),
            user.getAvatar()
        );
    }
}
