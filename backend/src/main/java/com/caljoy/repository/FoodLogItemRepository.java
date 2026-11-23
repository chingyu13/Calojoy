package com.caljoy.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.caljoy.model.FoodLogItem;

public interface FoodLogItemRepository extends JpaRepository<FoodLogItem, Long> {
}