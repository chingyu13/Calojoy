package com.caljoy.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.caljoy.model.NutritionTarget;
import com.caljoy.model.id.NutritionTargetId;

public interface NutritionTargetRepository
        extends JpaRepository<NutritionTarget, NutritionTargetId> {

    List<NutritionTarget> findByUserIdOrderByCalculatedAtAsc(Long userId);

    // Latest target calculated before the given time
    Optional<NutritionTarget> findFirstByUserIdAndCalculatedAtBeforeOrderByCalculatedAtDesc(
        Long userId,
        LocalDateTime before
    );

    Optional<NutritionTarget> findFirstByUserIdOrderByCalculatedAtAsc(
        Long userId
    );
}
