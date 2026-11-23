package com.caljoy.dto;

import java.time.LocalDate;

import com.caljoy.model.enums.InvitationType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record InvitationCreateRequest(
    @NotNull
    @Positive
    Long receiverId,

    @NotNull
    InvitationType type,

    @NotBlank
    String title,

    @NotNull
    LocalDate planDate,

    String note
) {
}
