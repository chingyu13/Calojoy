package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.AdminStatsResponse;
import com.caljoy.dto.QuestRequest;
import com.caljoy.dto.QuestResponse;
import com.caljoy.model.User;
import com.caljoy.model.enums.QuestAction;
import com.caljoy.model.enums.XpSourceType;
import com.caljoy.repository.UserRepository;
import com.caljoy.repository.XpTransactionRepository;
import com.caljoy.service.AdminService;
import com.caljoy.service.QuestService;

@DataJpaTest
@Import({AdminService.class, QuestService.class})
class QuestIntegrationTest {
    @Autowired QuestService quests;
    @Autowired AdminService admin;
    @Autowired UserRepository users;
    @Autowired XpTransactionRepository ledger;

    @Test void openAppQuestGoesToEveryoneWithAProfileAndPaysOnce() {
        User member = user("quest-member", "Member");
        user("quest-no-profile", null);

        QuestResponse sent = quests.send(new QuestRequest(QuestAction.OPEN_APP, 5.0, 30, null));

        assertEquals(1L, sent.sent());
        assertEquals(List.of(sent.id()), quests.open(member.getId()).stream().map(QuestResponse::id).toList());
        quests.claim(member.getId(), sent.id());
        assertTrue(quests.open(member.getId()).isEmpty());
        assertEquals(XpSourceType.SUGGESTION_BONUS, ledger.findByUserIdOrderByCreatedAtDesc(member.getId()).get(0).getSourceType());
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> quests.claim(member.getId(), sent.id())).getStatusCode().value());
    }

    @Test void sqlTargetsOnlyTheReturnedUsers() {
        User picked = user("quest-picked", "Picked");
        User other = user("quest-other", "Other");

        QuestResponse sent = quests.send(new QuestRequest(QuestAction.OPEN_APP, 5.0, 30,
            "SELECT user_id FROM users WHERE username = 'quest-picked'"));

        assertEquals(1L, sent.sent());
        assertEquals(1, quests.open(picked.getId()).size());
        assertTrue(quests.open(other.getId()).isEmpty());
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> quests.send(new QuestRequest(QuestAction.OPEN_APP, 5.0, 30, "DELETE FROM users"))).getStatusCode().value());
    }

    @Test void walkQuestNeedsAWalkLogged() {
        User member = user("quest-walker", "Walker");
        QuestResponse sent = quests.send(new QuestRequest(QuestAction.WALK_30_MIN, 10.0, 60, null));

        assertEquals(409, assertThrows(ResponseStatusException.class, () -> quests.claim(member.getId(), sent.id())).getStatusCode().value());
        assertTrue(ledger.findByUserIdOrderByCreatedAtDesc(member.getId()).isEmpty());
    }

    @Test void statsQueriesRun() {
        user("stats-member", "Member");
        AdminStatsResponse stats = admin.stats();
        assertTrue(stats.users() >= 1);
        assertTrue(stats.usersWithProfile() >= 1);
    }

    private User user(String username, String name) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@example.com");
        user.setPassword("encoded");
        user.setName(name);
        return users.saveAndFlush(user);
    }
}
