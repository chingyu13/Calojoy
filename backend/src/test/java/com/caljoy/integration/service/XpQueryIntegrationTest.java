package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import jakarta.persistence.EntityManager;
import com.caljoy.model.*;
import com.caljoy.model.enums.XpSourceType;
import com.caljoy.repository.*;
import com.caljoy.service.XpService;

@DataJpaTest
@Import(XpService.class)
class XpQueryIntegrationTest {
    @Autowired XpService service;
    @Autowired UserRepository users;
    @Autowired XpTransactionRepository transactions;
    @Autowired EntityManager entityManager;
    private static final LocalDate DAY = LocalDate.of(2026, 9, 14);

    @ParameterizedTest @CsvSource({"249.99,1", "250,2", "499.99,2", "500,3", "750,4"})
    void documentedLevelBoundariesUseOnlyThatUsersLifetimeXp(double points, int level) {
        User owner = user("level-owner"); User other = user("level-other");
        transaction(owner, points, DAY); transaction(other, 10000.0, DAY);
        entityManager.flush(); entityManager.clear();
        assertEquals(level, service.getLevel(owner.getId()));
        assertEquals(41, service.getLevel(other.getId()));
    }
    @Test void emptyHistoryHasLevelOneNoLatestAndEmptyLedger() {
        User owner = user("empty-xp");
        assertEquals(1, service.getLevel(owner.getId()));
        assertNull(service.getLatestXpTransaction(owner.getId()));
        assertEquals(List.of(), service.getXpTransactions(owner.getId()));
    }
    @Test void negativeAdjustmentChangesLevelWithoutDiscardingIt() {
        User owner = user("adjusted-xp");
        transaction(owner, 300.0, DAY); transaction(owner, -50.01, DAY.plusDays(1));
        assertEquals(1, service.getLevel(owner.getId()));
        transaction(owner, 0.01, DAY.plusDays(2));
        assertEquals(2, service.getLevel(owner.getId()));
    }
    @Test void latestAndLedgerOrderByCreationTimeRatherThanEventDateAndExcludeOtherUsers() {
        User owner = user("latest-owner"); User other = user("latest-other");
        XpTransaction older = transaction(owner, 10.0, DAY.plusDays(5));
        XpTransaction newer = transaction(owner, -2.5, DAY.minusDays(5));
        XpTransaction foreign = transaction(other, 999.0, DAY);
        entityManager.flush();
        setCreation(older, DAY.atTime(9, 0)); setCreation(newer, DAY.atTime(10, 0)); setCreation(foreign, DAY.atTime(11, 0));
        entityManager.clear();
        assertEquals(List.of(newer.getId(), older.getId()), service.getXpTransactions(owner.getId()).stream().map(XpTransaction::getId).toList());
        XpTransaction latest = service.getLatestXpTransaction(owner.getId());
        assertEquals(newer.getId(), latest.getId()); assertEquals(-2.5, latest.getPoints());
        assertEquals(DAY.minusDays(5), latest.getEventDate()); assertEquals(DAY.atTime(10, 0), latest.getCreatedAt());
        assertEquals(foreign.getId(), service.getLatestXpTransaction(other.getId()).getId());
    }
    private void setCreation(XpTransaction transaction, LocalDateTime time) {
        assertEquals(1, entityManager.createNativeQuery("update xp_transaction set created_at = :time where xp_transaction_id = :id")
            .setParameter("time", time).setParameter("id", transaction.getId()).executeUpdate());
    }
    private User user(String name) { User user = new User(); user.setEmail(name + "@example.com"); user.setPassword("encoded"); return users.saveAndFlush(user); }
    private XpTransaction transaction(User user, double points, LocalDate date) {
        XpTransaction tx = new XpTransaction(); tx.setUser(user); tx.setSourceType(points < 0 ? XpSourceType.ACTIVITY_EDIT : XpSourceType.ACTIVITY);
        tx.setPoints(points); tx.setEventDate(date); return transactions.saveAndFlush(tx);
    }
}
