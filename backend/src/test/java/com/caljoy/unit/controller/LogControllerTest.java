package com.caljoy.unit.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.caljoy.controller.LogController;
import com.caljoy.dto.ActivityLogResponse;
import com.caljoy.dto.FoodLogResponse;
import com.caljoy.dto.LogResponse;
import com.caljoy.dto.enums.LogType;
import com.caljoy.model.ActivityLog;
import com.caljoy.model.ActivityReference;
import com.caljoy.model.FoodLog;
import com.caljoy.model.User;
import com.caljoy.service.LogService;

@ExtendWith(MockitoExtension.class)
class LogControllerTest {

    private static final Long USER_ID = 42L;

    @Mock
    private LogService logService;

    @InjectMocks
    private LogController logController;

    @Test
    void getLogsMapsBothLogTypesAndSortsByEventTimeDescending() {
        LocalDateTime foodEventAt = LocalDateTime.of(2026, 9, 1, 9, 0);
        LocalDateTime activityEventAt = LocalDateTime.of(2026, 9, 1, 10, 0);
        User principal = new User();
        principal.setId(USER_ID);
        FoodLog foodLog = new FoodLog();
        foodLog.setId(1L);
        foodLog.setEventAt(foodEventAt);
        ActivityReference reference = new ActivityReference();
        reference.setId(20L);
        ActivityLog activityLog = new ActivityLog();
        activityLog.setId(2L);
        activityLog.setActivityReference(reference);
        activityLog.setEventAt(activityEventAt);
        when(logService.getFoodLogs(USER_ID, 0, 10, null, null, false))
            .thenReturn(List.of(foodLog));
        when(logService.getActivityLogs(USER_ID, 0, 10, null, null, false))
            .thenReturn(List.of(activityLog));

        List<LogResponse> result = logController.getLogs(
            principal,
            0,
            10,
            null,
            null,
            false
        );

        assertEquals(2, result.size());
        assertEquals(LogType.ACTIVITY, result.get(0).type());
        assertInstanceOf(ActivityLogResponse.class, result.get(0).log());
        assertEquals(activityEventAt, ((ActivityLogResponse) result.get(0).log()).eventAt());
        assertEquals(LogType.FOOD, result.get(1).type());
        assertInstanceOf(FoodLogResponse.class, result.get(1).log());
        assertEquals(foodEventAt, ((FoodLogResponse) result.get(1).log()).eventAt());
        verify(logService).getFoodLogs(USER_ID, 0, 10, null, null, false);
        verify(logService).getActivityLogs(USER_ID, 0, 10, null, null, false);
    }
}
