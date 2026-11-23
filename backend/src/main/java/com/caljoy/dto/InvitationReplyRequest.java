package com.caljoy.dto;

import com.caljoy.model.enums.InvitationStatus;

import jakarta.validation.constraints.NotNull;

// status is ACCEPTED or REJECTED
public record InvitationReplyRequest(
    @NotNull
    InvitationStatus status,

    String note
) {
}
