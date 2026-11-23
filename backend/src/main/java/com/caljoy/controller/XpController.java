package com.caljoy.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.caljoy.dto.XpTransactionResponse;
import com.caljoy.model.User;
import com.caljoy.model.XpTransaction;
import com.caljoy.service.XpService;

@RestController
@RequestMapping("/xp")
public class XpController {

    private final XpService xpService;

    public XpController(XpService xpService) {
        this.xpService = xpService;
    }

    // All of the signed-in user's XP rows, newest first.
    // Lifetime XP = sum of points; level = floor(lifetime / 250) + 1
    @GetMapping
    public List<XpTransactionResponse> getXpTransactions(
            @AuthenticationPrincipal User user) {

        return xpService.getXpTransactions(user.getId())
            .stream()
            .map(XpTransactionResponse::from)
            .toList();
    }


    @GetMapping("/level")
    public int getXpLevel(@AuthenticationPrincipal User user) {
        return xpService.getLevel(user.getId());
    }

    @GetMapping("/latest")
    public XpTransactionResponse getLatestXpTransaction(
            @AuthenticationPrincipal User user) {

        XpTransaction transaction =
            xpService.getLatestXpTransaction(user.getId());

        return transaction == null
            ? null
            : XpTransactionResponse.from(transaction);
    }

}
