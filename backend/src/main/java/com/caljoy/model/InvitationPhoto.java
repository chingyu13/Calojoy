package com.caljoy.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// The photo taken when an invitation is completed. Deleted 7 days later.
@Getter
@Setter
@Entity
@Table(name = "invitation_photos")
public class InvitationPhoto {

    @Id
    @Column(name = "invitation_id")
    private Long invitationId;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    // bytea on Postgres; the frontend compresses before upload
    @Column(name = "data", nullable = false, length = 1_048_576)
    private byte[] data;
}
