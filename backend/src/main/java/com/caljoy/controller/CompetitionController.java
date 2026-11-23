package com.caljoy.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.caljoy.dto.CurrentGroupResponse;
import com.caljoy.model.User;
import com.caljoy.service.CompetitionService;

@RestController
@RequestMapping("/competition")
public class CompetitionController {

    private final CompetitionService competitionService;

    public CompetitionController(CompetitionService competitionService) {
        this.competitionService = competitionService;
    }

    @GetMapping("/current")
    public CurrentGroupResponse getCurrentGroup(
            @AuthenticationPrincipal User user) {
        return competitionService.getCurrentGroup(user.getId());
    }
}
