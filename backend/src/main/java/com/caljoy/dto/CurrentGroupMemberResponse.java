package com.caljoy.dto;

public record CurrentGroupMemberResponse(
    Long userId,
    String name,
    int level,
    Double points,
    String avatar
) {
    public CurrentGroupMemberResponse(Long userId, String name, int level, Double points) {
        this(userId, name, level, points, null);
    }
}
