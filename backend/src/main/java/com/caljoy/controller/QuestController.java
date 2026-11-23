package com.caljoy.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.caljoy.dto.QuestResponse;
import com.caljoy.model.User;
import com.caljoy.service.QuestService;

@RestController
@RequestMapping("/quests")
public class QuestController {

    private final QuestService questService;

    public QuestController(QuestService questService) {
        this.questService = questService;
    }

    @GetMapping
    public List<QuestResponse> open(@AuthenticationPrincipal User user) {
        return questService.open(user.getId());
    }

    @PostMapping("/{id}/claim")
    public QuestResponse claim(@AuthenticationPrincipal User user, @PathVariable Long id) {
        return questService.claim(user.getId(), id);
    }
}
