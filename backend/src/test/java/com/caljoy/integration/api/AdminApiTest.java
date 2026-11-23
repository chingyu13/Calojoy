package com.caljoy.integration.api;

import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.AdminController;
import com.caljoy.model.User;
import com.caljoy.service.AdminService;
import com.caljoy.service.CompetitionService;
import com.caljoy.service.QuestService;

@WebMvcTest(AdminController.class)
@Import(CaljoySecurityConfig.class)
class AdminApiTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean AdminService adminService;
    @MockitoBean CompetitionService competitionService;
    @MockitoBean QuestService questService;

    @Test
    void regularUsersCannotOpenTheAdminApi() throws Exception {
        mockMvc.perform(get("/admin/stats").with(user(account(false))))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/regroup").with(csrf()).with(user(account(false))))
            .andExpect(status().isForbidden());

        verifyNoInteractions(adminService, competitionService, questService);
    }

    @Test
    void adminCanReadStatsAndRegroup() throws Exception {
        mockMvc.perform(get("/admin/stats").with(user(account(true))))
            .andExpect(status().isOk());
        mockMvc.perform(post("/admin/regroup").with(csrf()).with(user(account(true))))
            .andExpect(status().isOk());

        verify(competitionService).regroupNow();
    }

    private static User account(boolean admin) {
        User user = new User();
        user.setId(1L);
        user.setEmail("someone@example.com");
        user.setPassword("encoded");
        user.setAdmin(admin);
        return user;
    }
}
