package com.caljoy.dto;

import com.caljoy.model.Friendship;
import com.caljoy.model.enums.FriendshipStatus;

public record FriendshipResponse(
    String id,
    FriendUserResponse requester,
    FriendUserResponse receiver,
    FriendshipStatus status
) {
    public static FriendshipResponse from(Friendship friendship) {
        return new FriendshipResponse(
            friendship.getFriendshipId().toString(),
            FriendUserResponse.from(friendship.getRequester()),
            FriendUserResponse.from(friendship.getReceiver()),
            friendship.getStatus()
        );
    }
}
