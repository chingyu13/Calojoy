package com.caljoy.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.caljoy.model.User;

import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailOrUsername(String email, String username);
    boolean existsByEmail(String email);
    boolean existsByUsername(String username);

    // Weekly groups only include users who have saved a profile (name is required there).
    List<User> findByNameIsNotNull();

    // Friendship requests use this to lock both users in deterministic ID order.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :userId")
    Optional<User> findByIdForUpdate(@Param("userId") Long userId);

    @Query("""
        SELECT u
        FROM User u
        WHERE u.id <> :currentUserId
          AND u.name IS NOT NULL
          AND (
            LOWER(u.name) LIKE LOWER(CONCAT('%', :query, '%'))
            OR LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%'))
          )
        """)
    List<User> searchByNameOrEmail(
        @Param("currentUserId") Long currentUserId,
        @Param("query") String query
    );
}
