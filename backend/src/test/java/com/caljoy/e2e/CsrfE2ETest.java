package com.caljoy.e2e;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.caljoy.repository.UserRepository;
import com.caljoy.service.FoodAiService;
import com.caljoy.support.SchedulerIsolation;

import jakarta.servlet.http.Cookie;

/**
 * NF02 end to end, the way the SPA does it (apiClient.ts), with no test shortcut
 * for the token: GET /csrf sets the XSRF-TOKEN cookie, and every POST sends the
 * cookie plus the same value in X-XSRF-TOKEN.
 *
 * Own context on purpose: the csrf() test post-processor used by other tests swaps
 * the shared CsrfFilter's repository for one that never writes the cookie.
 */
@SpringBootTest(properties = "caljoy.test.context=real-csrf-cookie")
@Import(SchedulerIsolation.class)
@AutoConfigureMockMvc
class CsrfE2ETest {

    private static final String PASSWORD = "password123";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    @MockitoBean(enforceOverride = true)
    FoodAiService foodAiService;

    @Test
    void csrfEndpointIssuesAReadableSameSiteTokenCookieWithoutASession() throws Exception {
        Cookie cookie = csrfCookie();

        assertFalse(cookie.getValue().isBlank());
        assertFalse(cookie.isHttpOnly(), "the SPA must be able to read it");
        assertEquals("/", cookie.getPath());
        assertEquals("Lax", cookie.getAttribute("SameSite"));
    }

    @Test
    void mutatingRequestWithoutTheTokenIsRejectedAndChangesNothing() throws Exception {
        String email = "csrf-missing@example.com";

        mvc.perform(post("/user").contentType(MediaType.APPLICATION_JSON).content(registration(email)))
            .andExpect(status().isForbidden());

        assertFalse(users.existsByEmail(email));
    }

    @Test
    void mutatingRequestWithAHeaderThatDoesNotMatchTheCookieIsRejected() throws Exception {
        String email = "csrf-mismatch@example.com";

        mvc.perform(post("/user").cookie(csrfCookie()).header("X-XSRF-TOKEN", "forged")
                .contentType(MediaType.APPLICATION_JSON).content(registration(email)))
            .andExpect(status().isForbidden());

        assertFalse(users.existsByEmail(email));
    }

    @Test
    void registerLoginAndLogoutSucceedWithTheTokenFromTheCookie() throws Exception {
        String email = "csrf-valid@example.com";
        Cookie token = csrfCookie();

        mvc.perform(post("/user").cookie(token).header("X-XSRF-TOKEN", token.getValue())
                .contentType(MediaType.APPLICATION_JSON).content(registration(email)))
            .andExpect(status().isCreated());
        assertTrue(users.existsByEmail(email));

        // A login form post without the token never reaches authentication
        mvc.perform(post("/login").param("username", email).param("password", PASSWORD))
            .andExpect(status().isForbidden());

        MockHttpSession session = (MockHttpSession) mvc.perform(post("/login")
                .cookie(token).header("X-XSRF-TOKEN", token.getValue())
                .param("username", email).param("password", PASSWORD))
            .andExpect(status().is3xxRedirection())
            .andReturn().getRequest().getSession(false);
        assertNotNull(session);
        mvc.perform(get("/user").session(session)).andExpect(status().isOk());

        // Another site cannot log the user out either: no token, no logout
        mvc.perform(post("/logout").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/user").session(session)).andExpect(status().isOk());

        // Login cleared the browser's cookie, so the SPA fetches a fresh token first
        Cookie fresh = csrfCookie();
        mvc.perform(post("/logout").session(session).cookie(fresh).header("X-XSRF-TOKEN", fresh.getValue()))
            .andExpect(status().isNoContent());
        mvc.perform(get("/user").session(session)).andExpect(status().isUnauthorized());
    }

    private Cookie csrfCookie() throws Exception {
        Cookie cookie = mvc.perform(get("/csrf"))
            .andExpect(status().isNoContent())
            .andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie);
        return cookie;
    }

    private static String registration(String email) {
        return """
            {"email": "%s", "password": "%s"}
            """.formatted(email, PASSWORD);
    }
}
