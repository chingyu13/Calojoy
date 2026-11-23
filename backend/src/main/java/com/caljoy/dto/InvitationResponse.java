package com.caljoy.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.caljoy.model.ActivityLog;
import com.caljoy.model.Invitation;
import com.caljoy.model.enums.InvitationStatus;
import com.caljoy.model.enums.InvitationType;

public record InvitationResponse(
    Long id,
    InvitationType type,
    String title,
    LocalDate planDate,
    InvitationStatus status,
    FriendUserResponse requester,
    FriendUserResponse receiver,
    Notes notes,
    Long completedBy,
    Activity activity,
    boolean hasPhoto,
    LocalDateTime createdAt,
    LocalDateTime repliedAt,
    LocalDateTime completedAt
) {
    public record Notes(String invite, String reply, String complete) {
    }

    // The activity log that completed an activity invite
    public record Activity(
        String activityName,
        Double detail1Value,
        String detail1Unit,
        Double detail2Value,
        String detail2Unit,
        Double caloriesBurned,
        LocalDateTime eventAt
    ) {
        static Activity from(ActivityLog log) {
            return new Activity(
                log.getActivityReference().getActivityName(),
                log.getDetail1Value(),
                log.getActivityReference().getDetail1Unit(),
                log.getDetail2Value(),
                log.getActivityReference().getDetail2Unit(),
                log.getCaloriesBurned(),
                log.getEventAt()
            );
        }
    }

    public static InvitationResponse from(Invitation invitation) {
        return new InvitationResponse(
            invitation.getId(),
            invitation.getType(),
            invitation.getTitle(),
            invitation.getPlanDate(),
            invitation.getStatus(),
            FriendUserResponse.from(invitation.getRequester()),
            FriendUserResponse.from(invitation.getReceiver()),
            new Notes(
                invitation.getInviteNote(),
                invitation.getReplyNote(),
                invitation.getCompleteNote()
            ),
            invitation.getCompletedBy() == null ? null : invitation.getCompletedBy().getId(),
            invitation.getActivityLog() == null ? null : Activity.from(invitation.getActivityLog()),
            invitation.isHasPhoto(),
            invitation.getCreatedAt(),
            invitation.getRepliedAt(),
            invitation.getCompletedAt()
        );
    }
}
