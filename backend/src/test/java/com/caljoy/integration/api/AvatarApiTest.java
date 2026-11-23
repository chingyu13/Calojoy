package com.caljoy.integration.api;

import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.UserController;
import com.caljoy.model.User;
import com.caljoy.service.UserService;

@WebMvcTest(UserController.class)
@Import(CaljoySecurityConfig.class)
class AvatarApiTest {

    private static final Long CURRENT_USER_ID = 42L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void saveAvatarStoresAValidPickForThePrincipal() throws Exception {
        mockMvc.perform(put("/user/avatar").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatar\":\"curious:mint:0.5,-0.25\"}"))
            .andExpect(status().isNoContent());

        verify(userService).saveAvatar(CURRENT_USER_ID, "curious:mint:0.5,-0.25");
    }

    @Test
    void saveAvatarAcceptsCreatorFacesOwnColoursAndTheRainbow() throws Exception {
        for (String good : new String[] {
            "x0123abcz:yellow:0,0",
            "calm:#A1b2C3:0,0",
            "proud:rainbow:-1,1",
        }) {
            mockMvc.perform(put("/user/avatar").with(csrf())
                    .with(user(currentUser()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"avatar\":\"" + good + "\"}"))
                .andExpect(status().isNoContent());

            verify(userService).saveAvatar(CURRENT_USER_ID, good);
        }
    }

    @Test
    void saveAvatarAcceptsNullToResetToTheDefaultFace() throws Exception {
        mockMvc.perform(put("/user/avatar").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatar\":null}"))
            .andExpect(status().isNoContent());

        verify(userService).saveAvatar(CURRENT_USER_ID, null);
    }

    @Test
    void saveAvatarRejectsUnknownFacesColoursAndLooks() throws Exception {
        for (String bad : new String[] {
            "angry:yellow:0,0",
            "calm:green:0,0",
            "calm:yellow:2,0",
            "calm:yellow:0",
            "<script>",
            "x0123abc:yellow:0,0",
            "xABCDEFGH:yellow:0,0",
            "calm:#12345:0,0",
            "calm:#12345g:0,0",
            "calm:rainbows:0,0",
        }) {
            mockMvc.perform(put("/user/avatar").with(csrf())
                    .with(user(currentUser()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"avatar\":\"" + bad + "\"}"))
                .andExpect(status().isBadRequest());
        }

        verifyNoInteractions(userService);
    }

    @Test
    void saveAvatarRequiresSignIn() throws Exception {
        mockMvc.perform(put("/user/avatar").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"avatar\":\"calm:yellow:0,0\"}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
    }

    private User currentUser() {
        User user = new User();
        user.setId(CURRENT_USER_ID);
        user.setEmail("current@example.com");
        user.setUsername("current-user");
        user.setPassword("{noop}secret");
        return user;
    }
}
