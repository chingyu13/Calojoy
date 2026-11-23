package com.caljoy.dto;

import java.time.LocalDateTime;

import com.caljoy.model.Quest;
import com.caljoy.model.enums.QuestAction;

// sent / completed are only filled in for the admin list
public record QuestResponse(
    Long id,
    QuestAction action,
    Double points,
    LocalDateTime createdAt,
    LocalDateTime expiresAt,
    Long sent,
    Long completed
) {
    public static QuestResponse from(Quest quest, Long sent, Long completed) {
        return new QuestResponse(
            quest.getId(),
            quest.getAction(),
            quest.getPoints(),
            quest.getCreatedAt(),
            quest.getExpiresAt(),
            sent,
            completed
        );
    }
}
