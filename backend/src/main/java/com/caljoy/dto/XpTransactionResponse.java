package com.caljoy.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.caljoy.model.XpTransaction;
import com.caljoy.model.enums.XpSourceType;

public record XpTransactionResponse(
    Long xpTransactionId,
    XpSourceType sourceType,
    Long foodLogId,
    Long activityLogId,
    Double points,
    LocalDate eventDate,
    LocalDateTime createdAt
) {

    public static XpTransactionResponse from(XpTransaction transaction) {
        return new XpTransactionResponse(
            transaction.getId(),
            transaction.getSourceType(),
            transaction.getFoodLog() == null ? null : transaction.getFoodLog().getId(),
            transaction.getActivityLog() == null ? null : transaction.getActivityLog().getId(),
            transaction.getPoints(),
            transaction.getEventDate(),
            transaction.getCreatedAt()
        );
    }
}
