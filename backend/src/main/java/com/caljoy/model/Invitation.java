package com.caljoy.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SourceType;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.caljoy.model.enums.InvitationStatus;
import com.caljoy.model.enums.InvitationType;

// A friend's invite to eat or do an activity together, within the next three days.
@Getter
@Setter
@Entity
@Table(name = "invitations")
public class Invitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "invitation_id")
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    private User requester;

    @ManyToOne(optional = false)
    @JoinColumn(name = "receiver_id", nullable = false)
    private User receiver;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private InvitationType type;

    // "beef noodles", "jogging"
    @Column(name = "title", nullable = false, length = 40)
    private String title;

    @Column(name = "plan_date", nullable = false)
    private LocalDate planDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private InvitationStatus status;

    // One short message per stage, each up to 30 words
    @Column(name = "invite_note", length = 150)
    private String inviteNote;

    @Column(name = "reply_note", length = 150)
    private String replyNote;

    @Column(name = "complete_note", length = 150)
    private String completeNote;

    // Whoever completed it; the other person gets the notification
    @ManyToOne
    @JoinColumn(name = "completed_by")
    private User completedBy;

    // Activity invites can point at the log that fulfilled them
    @ManyToOne
    @JoinColumn(name = "activity_log_id")
    private ActivityLog activityLog;

    // The bytes live in invitation_photos so listing invites stays light
    @Column(name = "has_photo", nullable = false)
    private boolean hasPhoto;

    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "replied_at")
    private LocalDateTime repliedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;
}
