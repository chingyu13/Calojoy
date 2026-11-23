package com.caljoy.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

@NoRepositoryBean
public interface LogRepository<T, ID>
        extends JpaRepository<T, ID> {

    Optional<T> findByIdAndUserId(
            ID id,
            Long userId
    );


    List<T> findByUserId(
            Long userId,
            Pageable pageable
    );

    List<T> findByUserIdAndDeletedAtIsNull(
            Long userId,
            Pageable pageable
    );

    List<T> findByUserIdAndEventAtBefore(
            Long userId,
            LocalDateTime before,
            Pageable pageable
    );

    List<T> findByUserIdAndDeletedAtIsNullAndEventAtBefore(
            Long userId,
            LocalDateTime before,
            Pageable pageable
    );

    List<T> findByUserIdAndEventAtAfter(
            Long userId,
            LocalDateTime after,
            Pageable pageable
    );

    List<T> findByUserIdAndDeletedAtIsNullAndEventAtAfter(
            Long userId,
            LocalDateTime after,
            Pageable pageable
    );

    List<T> findByUserIdAndEventAtBetween(
            Long userId,
            LocalDateTime after,
            LocalDateTime before,
            Pageable pageable
    );

    List<T> findByUserIdAndDeletedAtIsNullAndEventAtBetween(
            Long userId,
            LocalDateTime after,
            LocalDateTime before,
            Pageable pageable
    );
}