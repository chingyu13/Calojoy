package com.caljoy.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.caljoy.model.Invitation;

import jakarta.persistence.LockModeType;

public interface InvitationRepository extends JpaRepository<Invitation, Long> {

    // Sent or received, newest first
    @Query("""
        SELECT i
        FROM Invitation i
        JOIN FETCH i.requester
        JOIN FETCH i.receiver
        LEFT JOIN FETCH i.completedBy
        LEFT JOIN FETCH i.activityLog a
        LEFT JOIN FETCH a.activityReference
        WHERE (i.requester.id = :userId OR i.receiver.id = :userId)
          AND i.createdAt >= :since
        ORDER BY i.createdAt DESC, i.id DESC
        """)
    List<Invitation> findRecentByUserId(
        @Param("userId") Long userId,
        @Param("since") LocalDateTime since
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT i
        FROM Invitation i
        JOIN FETCH i.requester
        JOIN FETCH i.receiver
        WHERE i.id = :id
        """)
    Optional<Invitation> findByIdForUpdate(@Param("id") Long id);

    // Completed long enough ago that the photo is no longer shown
    @Query("""
        SELECT i.id
        FROM Invitation i
        WHERE i.hasPhoto = true
          AND i.completedAt < :cutoff
        """)
    List<Long> findIdsWithPhotoCompletedBefore(@Param("cutoff") LocalDateTime cutoff);

    @Modifying
    @Query("UPDATE Invitation i SET i.hasPhoto = false WHERE i.id IN :ids")
    int clearPhotoFlags(@Param("ids") List<Long> ids);
}
