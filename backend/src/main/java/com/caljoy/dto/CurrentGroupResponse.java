package com.caljoy.dto;

import java.time.LocalDateTime;
import java.util.List;

public record CurrentGroupResponse(
    Long groupId,
    LocalDateTime weekStartAt,
    List<CurrentGroupMemberResponse> members
) {
}
