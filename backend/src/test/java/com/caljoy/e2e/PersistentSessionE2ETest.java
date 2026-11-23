package com.caljoy.e2e;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.caljoy.model.Location;
import com.caljoy.model.User;
import com.caljoy.repository.LocationRepository;
import com.caljoy.repository.UserRepository;

@SpringBootTest(properties = {"app.session.jdbc.enabled=true", "app.maintenance.scheduling-enabled=false"})
@AutoConfigureMockMvc
class PersistentSessionE2ETest {
    @Autowired MockMvc mvc;
    @Autowired LocationRepository locations;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;

    @Test
    void loginCanBeRestoredFromTheDatabaseUsingOnlyTheCookie() throws Exception {
        Location city = new Location();
        city.setCityId(908_001L);
        city.setCountry("Australia");
        city.setCity("Sydney");
        city.setTimezone("Australia/Sydney");
        locations.saveAndFlush(city);

        User user = new User();
        user.setEmail("persistent-session@example.com");
        user.setUsername("persistentsession");
        user.setPassword(passwords.encode("test-password"));
        user.setCity(city);
        users.saveAndFlush(user);

        var token = mvc.perform(get("/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(token);
        var session = mvc.perform(post("/login")
                .cookie(token).header("X-XSRF-TOKEN", token.getValue())
                .param("username", user.getEmail()).param("password", "test-password"))
            .andExpect(status().is3xxRedirection())
            .andReturn().getResponse().getCookie("JSESSIONID");
        assertNotNull(session);

        mvc.perform(get("/user").cookie(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(user.getId()))
            .andExpect(jsonPath("$.email").value(user.getEmail()));
    }
}
