package com.caljoy.dto;

import com.caljoy.model.User;

public record UserResponse(
    Long id,
    String email,
    String username,
    boolean admin
) {
    public static UserResponse from(User user) {
        return new UserResponse(
            user.getId(),
            user.getEmail(),
            user.getUsername(),
            Boolean.TRUE.equals(user.getAdmin())
        );
    }
}
