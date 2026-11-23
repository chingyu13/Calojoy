package com.caljoy.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.caljoy.dto.AdminStatsResponse;
import com.caljoy.dto.QuestRequest;
import com.caljoy.dto.QuestResponse;
import com.caljoy.service.AdminService;
import com.caljoy.service.CompetitionService;
import com.caljoy.service.QuestService;

import jakarta.validation.Valid;

// Admin role only (CaljoySecurityConfig)
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final AdminService adminService;
    private final CompetitionService competitionService;
    private final QuestService questService;

    public AdminController(
            AdminService adminService,
            CompetitionService competitionService,
            QuestService questService) {
        this.adminService = adminService;
        this.competitionService = competitionService;
        this.questService = questService;
    }

    @GetMapping("/stats")
    public AdminStatsResponse stats() {
        return adminService.stats();
    }

    @PostMapping("/regroup")
    public AdminStatsResponse regroup() {
        competitionService.regroupNow();
        return adminService.stats();
    }

    @GetMapping("/quests")
    public List<QuestResponse> quests() {
        return questService.recent();
    }

    @PostMapping("/quests")
    public QuestResponse sendQuest(@Valid @RequestBody QuestRequest request) {
        return questService.send(request);
    }
}
