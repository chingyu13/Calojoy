package com.caljoy.integration.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import com.caljoy.model.User;
import com.caljoy.model.XpTransaction;
import com.caljoy.model.enums.XpSourceType;
import com.caljoy.repository.UserRepository;
import com.caljoy.repository.XpTransactionRepository;
import com.caljoy.repository.XpTransactionRepository.UserPoints;

@DataJpaTest
class XpTransactionRepositoryTest {

    private static final LocalDate START_DATE = LocalDate.of(2026, 9, 14);
    private static final LocalDate END_DATE = START_DATE.plusDays(7);

    @Autowired
    private XpTransactionRepository xpTransactionRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void aggregatesWeeklyPointsForMultipleUsersWithinHalfOpenDateRange() {
        User alice = saveUser("xp-alice");
        User bob = saveUser("xp-bob");
        User outsideGroup = saveUser("xp-outside");

        saveTransaction(alice, XpSourceType.FOOD, 10.0, START_DATE);
        saveTransaction(
            alice,
            XpSourceType.ACTIVITY_EDIT,
            -3.0,
            START_DATE.plusDays(2)
        );
        saveTransaction(
            alice,
            XpSourceType.STREAK_CHALLENGE_BONUS,
            100.0,
            START_DATE.plusDays(3)
        );
        saveTransaction(alice, XpSourceType.FOOD, 20.0, END_DATE);
        saveTransaction(
            alice,
            XpSourceType.FOOD,
            50.0,
            START_DATE.minusDays(1)
        );

        saveTransaction(
            bob,
            XpSourceType.ACTIVITY,
            4.5,
            END_DATE.minusDays(1)
        );
        saveTransaction(
            bob,
            XpSourceType.STREAK_CHALLENGE_BONUS,
            40.0,
            START_DATE
        );
        saveTransaction(
            outsideGroup,
            XpSourceType.NUTRITION_BONUS,
            25.0,
            START_DATE
        );

        List<UserPoints> result = xpTransactionRepository
            .sumWeeklyPointsByUserIds(
                List.of(alice.getId(), bob.getId()),
                START_DATE,
                END_DATE
            );
        Map<Long, Double> pointsByUser = result.stream().collect(
            Collectors.toMap(UserPoints::getUserId, UserPoints::getPoints)
        );

        assertEquals(2, pointsByUser.size());
        assertEquals(7.0, pointsByUser.get(alice.getId()), 0.0001);
        assertEquals(4.5, pointsByUser.get(bob.getId()), 0.0001);
    }

    private User saveUser(String username) {
        User user = new User();
        user.setEmail(username + "@example.com");
        user.setUsername(username);
        user.setName(username);
        user.setPassword("encoded-password");
        return userRepository.saveAndFlush(user);
    }

    private XpTransaction saveTransaction(
            User user,
            XpSourceType sourceType,
            Double points,
            LocalDate eventDate) {
        XpTransaction transaction = new XpTransaction();
        transaction.setUser(user);
        transaction.setSourceType(sourceType);
        transaction.setPoints(points);
        transaction.setEventDate(eventDate);
        return xpTransactionRepository.saveAndFlush(transaction);
    }
}
