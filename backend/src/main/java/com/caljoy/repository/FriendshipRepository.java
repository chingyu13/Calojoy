package com.caljoy.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.caljoy.model.Friendship;
import com.caljoy.model.enums.FriendshipStatus;

import jakarta.persistence.LockModeType;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

    @Query("""
        SELECT f
        FROM Friendship f
        JOIN FETCH f.requester
        JOIN FETCH f.receiver
        WHERE (f.requester.id = :userId OR f.receiver.id = :userId)
          AND f.status IN :statuses
        ORDER BY f.createdAt DESC, f.friendshipId DESC
        """)
    List<Friendship> findVisibleByUserId(
        @Param("userId") Long userId,
        @Param("statuses") Collection<FriendshipStatus> statuses
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT f
        FROM Friendship f
        JOIN FETCH f.requester
        JOIN FETCH f.receiver
        WHERE (
            (f.requester.id = :firstUserId AND f.receiver.id = :secondUserId)
            OR
            (f.requester.id = :secondUserId AND f.receiver.id = :firstUserId)
        )
          AND f.status IN :statuses
        """)
    List<Friendship> findActiveBetweenForUpdate(
        @Param("firstUserId") Long firstUserId,
        @Param("secondUserId") Long secondUserId,
        @Param("statuses") Collection<FriendshipStatus> statuses
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT f
        FROM Friendship f
        JOIN FETCH f.requester
        JOIN FETCH f.receiver
        WHERE f.friendshipId = :friendshipId
        """)
    Optional<Friendship> findByIdForUpdate(
        @Param("friendshipId") Long friendshipId
    );

        @Query("""
        SELECT f
        FROM Friendship f
        WHERE f.status = :status
        AND f.requester.id IN :userIds
        AND f.receiver.id IN :userIds
        """)
    List<Friendship> findAcceptedBetweenUsers(
        @Param("userIds") Collection<Long> userIds,
        @Param("status") FriendshipStatus status
    );
}
