package com.caljoy.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "current_group")
public class CurrentGroup {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @OneToOne(optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private User user;

    @Column(name = "group_id", nullable = false)
    private Long groupId;

    @Column(name = "last_group_id")
    private Long lastGroupId;

    @Column(name = "week_start_at", nullable = false)
    private LocalDateTime weekStartAt;
}
