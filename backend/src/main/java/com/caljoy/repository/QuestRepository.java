package com.caljoy.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.caljoy.model.Quest;

public interface QuestRepository extends JpaRepository<Quest, Long> {

    List<Quest> findTop20ByOrderByCreatedAtDesc();
}
