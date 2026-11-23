package com.caljoy.integration.api;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.UserController;
import com.caljoy.dto.UserSearchResponse;
import com.caljoy.model.User;
import com.caljoy.service.UserService;

@WebMvcTest(UserController.class)
@Import(CaljoySecurityConfig.class)
class UserSearchApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void searchUsesAuthenticatedPrincipalAndReturnsOnlyPublicSearchFields() throws Exception {
        User principal = principal(42L);
        when(userService.searchUsers(42L, "  ann  ")).thenReturn(List.of(
            new UserSearchResponse(7L, "Ann"),
            new UserSearchResponse(8L, "Joanne")
        ));

        mockMvc.perform(get("/user/search")
                .param("query", "  ann  ")
                .accept(MediaType.APPLICATION_JSON)
                .with(user(principal)))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$").isArray())
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].*", hasSize(3)))
            .andExpect(jsonPath("$[0].userId").value(7))
            .andExpect(jsonPath("$[0].name").value("Ann"))
            .andExpect(jsonPath("$[0].email").doesNotExist())
            .andExpect(jsonPath("$[1].*", hasSize(3)))
            .andExpect(jsonPath("$[1].userId").value(8))
            .andExpect(jsonPath("$[1].name").value("Joanne"))
            .andExpect(jsonPath("$[1].email").doesNotExist());

        verify(userService).searchUsers(42L, "  ann  ");
    }

    @Test
    void searchRejectsBlankQueryBeforeCallingService() throws Exception {
        mockMvc.perform(get("/user/search")
                .param("query", "   ")
                .accept(MediaType.APPLICATION_JSON)
                .with(user(principal(42L))))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    @Test
    void searchRejectsUnauthenticatedRequestUsingConfiguredApiEntryPoint() throws Exception {
        mockMvc.perform(get("/user/search")
                .param("query", "ann")
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
    }

    private User principal(Long id) {
        User principal = new User();
        principal.setId(id);
        principal.setEmail("signed-in@example.com");
        principal.setUsername("signed-in@example.com");
        principal.setPassword("encoded-password");
        return principal;
    }
}
