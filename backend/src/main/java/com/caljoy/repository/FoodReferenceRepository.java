package com.caljoy.repository;

import com.caljoy.model.FoodReference;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface FoodReferenceRepository extends JpaRepository<FoodReference, Long> {
    List<FoodReference> findAllByOrderByFoodNameAsc();
}
