package com.caljoy.integration.api;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.json.JsonCompareMode.STRICT;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.XpController;
import com.caljoy.model.*;
import com.caljoy.model.enums.XpSourceType;
import com.caljoy.service.XpService;

@WebMvcTest(XpController.class)
@Import(CaljoySecurityConfig.class)
class XpApiTest {
    @Autowired MockMvc mvc;
    @MockitoBean XpService service;
    @ParameterizedTest @ValueSource(strings = {"/xp", "/xp/level", "/xp/latest"})
    void xpRoutesRequireAuthenticationWithoutServiceAccess(String route) throws Exception {
        mvc.perform(get(route)).andExpect(status().isUnauthorized()); verifyNoInteractions(service);
    }
    @Test void levelUsesPrincipalNotAnInjectedOtherUserParameter() throws Exception {
        when(service.getLevel(42L)).thenReturn(3);
        mvc.perform(get("/xp/level").param("userId", "999").with(user(principal())))
            .andExpect(status().isOk()).andExpect(content().string("3"));
        verify(service).getLevel(42L); verifyNoMoreInteractions(service);
    }
    @Test void noLatestHasOkEmptyBodyNotAnInventedTransaction() throws Exception {
        when(service.getLatestXpTransaction(42L)).thenReturn(null);
        mvc.perform(get("/xp/latest").with(user(principal())))
            .andExpect(status().isOk()).andExpect(content().string(""));
        verify(service).getLatestXpTransaction(42L); verifyNoMoreInteractions(service);
    }
    @ParameterizedTest @ValueSource(strings = {"FOOD", "ACTIVITY", "STREAK_CHALLENGE_BONUS"})
    void latestMapsExactlySevenFieldsAndOnlyTheApplicableLogReference(String source) throws Exception {
        XpTransaction tx = transaction(source);
        when(service.getLatestXpTransaction(42L)).thenReturn(tx);
        String food = source.equals("FOOD") ? "91" : "null";
        String activity = source.equals("ACTIVITY") ? "92" : "null";
        mvc.perform(get("/xp/latest").param("userId", "999").with(user(principal())))
            .andExpect(status().isOk()).andExpect(content().json("""
                {"xpTransactionId":7,"sourceType":"%s","foodLogId":%s,"activityLogId":%s,
                 "points":%s,"eventDate":"2026-09-14","createdAt":"2026-09-15T10:30:00"}
                """.formatted(source, food, activity, source.equals("STREAK_CHALLENGE_BONUS") ? "15.0" : "15.5"), STRICT));
        verify(service).getLatestXpTransaction(42L); verifyNoMoreInteractions(service);
    }
    // The service is mocked here; repository ordering is verified in XpQueryIntegrationTest.
    @Test void ledgerPreservesServiceOrderWithoutDisclosingUserFields() throws Exception {
        XpTransaction newest = transaction("ACTIVITY"); XpTransaction old = transaction("STREAK_CHALLENGE_BONUS"); old.setId(6L);
        when(service.getXpTransactions(42L)).thenReturn(List.of(newest, old));
        mvc.perform(get("/xp").with(user(principal())))
            .andExpect(status().isOk()).andExpect(content().json("""
                [{"xpTransactionId":7,"sourceType":"ACTIVITY","foodLogId":null,"activityLogId":92,"points":15.5,
                  "eventDate":"2026-09-14","createdAt":"2026-09-15T10:30:00"},
                 {"xpTransactionId":6,"sourceType":"STREAK_CHALLENGE_BONUS","foodLogId":null,"activityLogId":null,"points":15.0,
                  "eventDate":"2026-09-14","createdAt":"2026-09-15T10:30:00"}]
                """, STRICT));
        verify(service).getXpTransactions(42L); verifyNoMoreInteractions(service);
    }
    private static User principal() { User user = new User(); user.setId(42L); user.setEmail("xp@example.com"); user.setPassword("encoded"); return user; }
    private static XpTransaction transaction(String source) {
        XpTransaction tx = new XpTransaction(); tx.setId(7L); tx.setUser(principal()); tx.setSourceType(XpSourceType.valueOf(source));
        tx.setPoints(source.equals("STREAK_CHALLENGE_BONUS") ? 15.0 : 15.5); tx.setEventDate(LocalDate.of(2026, 9, 14)); tx.setCreatedAt(LocalDateTime.of(2026, 9, 15, 10, 30));
        if (source.equals("FOOD")) { FoodLog food = new FoodLog(); food.setId(91L); tx.setFoodLog(food); }
        if (source.equals("ACTIVITY")) { ActivityLog activity = new ActivityLog(); activity.setId(92L); tx.setActivityLog(activity); }
        return tx;
    }
}
