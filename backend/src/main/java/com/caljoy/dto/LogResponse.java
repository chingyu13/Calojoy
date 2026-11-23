package com.caljoy.dto;

import com.caljoy.dto.enums.LogType;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

public record LogResponse(
    LogType type,

    @JsonUnwrapped
    Object log
) {
}