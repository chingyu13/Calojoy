package com.caljoy.e2e;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import com.caljoy.support.SchedulerIsolation;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.caljoy.model.Friendship;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.repository.FriendshipRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.FoodAiService;
import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@Import(SchedulerIsolation.class)
@AutoConfigureMockMvc
class FriendshipE2ETest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FriendshipRepository friendshipRepository;

    @MockitoBean(enforceOverride = true)
    private FoodAiService foodAiService;

    @Test
    void friendshipLifecycleRequestAcceptAndListForBothUsers()
            throws Exception {
        String userAEmail = "friend-a-lifecycle-e2e@example.com";
        String userBEmail = "friend-b-lifecycle-e2e@example.com";
        String password = "password123";

        mockMvc.perform(
            post("/user").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "email": "%s",
                        "password": "%s"
                    }
                    """.formatted(userAEmail, password))
        )
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.email").value(userAEmail));

        mockMvc.perform(
            post("/user").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "email": "%s",
                        "password": "%s"
                    }
                    """.formatted(userBEmail, password))
        )
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.email").value(userBEmail));

        MvcResult userALogin = mockMvc.perform(
            post("/login").with(csrf())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", userAEmail)
                .param("password", password)
        )
        .andExpect(status().is3xxRedirection())
        .andReturn();

        MockHttpSession sessionA = (MockHttpSession) userALogin
            .getRequest()
            .getSession(false);
        assertNotNull(sessionA);

        MvcResult userBLogin = mockMvc.perform(
            post("/login").with(csrf())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", userBEmail)
                .param("password", password)
        )
        .andExpect(status().is3xxRedirection())
        .andReturn();

        MockHttpSession sessionB = (MockHttpSession) userBLogin
            .getRequest()
            .getSession(false);
        assertNotNull(sessionB);
        assertNotEquals(sessionA.getId(), sessionB.getId());

        User userA = userRepository
            .findByEmailOrUsername(userAEmail, userAEmail)
            .orElseThrow();
        User userB = userRepository
            .findByEmailOrUsername(userBEmail, userBEmail)
            .orElseThrow();

        MvcResult createResult = mockMvc.perform(
            post("/friendships").with(csrf())
                .session(sessionA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "receiverId": %d
                    }
                    """.formatted(userB.getId()))
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", aMapWithSize(4)))
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.requester", aMapWithSize(3)))
        .andExpect(jsonPath("$.requester.userId")
            .value(userA.getId().intValue()))
        .andExpect(jsonPath("$.receiver", aMapWithSize(3)))
        .andExpect(jsonPath("$.receiver.userId")
            .value(userB.getId().intValue()))
        .andReturn();

        String friendshipId = JsonPath.read(
            createResult.getResponse().getContentAsString(),
            "$.id"
        );
        Long persistedFriendshipId = Long.valueOf(friendshipId);

        Friendship pendingFriendship = friendshipRepository
            .findById(persistedFriendshipId)
            .orElseThrow();
        assertEquals(FriendshipStatus.PENDING, pendingFriendship.getStatus());
        assertEquals(userA.getId(), pendingFriendship.getRequester().getId());
        assertEquals(userB.getId(), pendingFriendship.getReceiver().getId());

        mockMvc.perform(
            post("/friendships/{id}/response", friendshipId).with(csrf())
                .session(sessionB)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "status": "ACCEPTED"
                    }
                    """)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", aMapWithSize(4)))
        .andExpect(jsonPath("$.id").value(friendshipId))
        .andExpect(jsonPath("$.status").value("ACCEPTED"))
        .andExpect(jsonPath("$.requester", aMapWithSize(3)))
        .andExpect(jsonPath("$.requester.userId")
            .value(userA.getId().intValue()))
        .andExpect(jsonPath("$.receiver", aMapWithSize(3)))
        .andExpect(jsonPath("$.receiver.userId")
            .value(userB.getId().intValue()));

        Friendship acceptedFriendship = friendshipRepository
            .findById(persistedFriendshipId)
            .orElseThrow();
        assertEquals(
            pendingFriendship.getFriendshipId(),
            acceptedFriendship.getFriendshipId()
        );
        assertEquals(
            FriendshipStatus.ACCEPTED,
            acceptedFriendship.getStatus()
        );

        long pairRowCount = friendshipRepository.findAll().stream()
            .filter(friendship -> isSamePair(friendship, userA, userB))
            .count();
        assertEquals(1, pairRowCount);

        mockMvc.perform(
            get("/friendships")
                .session(sessionA)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0]", aMapWithSize(4)))
        .andExpect(jsonPath("$[0].id").value(friendshipId))
        .andExpect(jsonPath("$[0].status").value("ACCEPTED"))
        .andExpect(jsonPath("$[0].requester", aMapWithSize(3)))
        .andExpect(jsonPath("$[0].requester.userId")
            .value(userA.getId().intValue()))
        .andExpect(jsonPath("$[0].receiver", aMapWithSize(3)))
        .andExpect(jsonPath("$[0].receiver.userId")
            .value(userB.getId().intValue()));

        mockMvc.perform(
            get("/friendships")
                .session(sessionB)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0]", aMapWithSize(4)))
        .andExpect(jsonPath("$[0].id").value(friendshipId))
        .andExpect(jsonPath("$[0].status").value("ACCEPTED"))
        .andExpect(jsonPath("$[0].requester", aMapWithSize(3)))
        .andExpect(jsonPath("$[0].requester.userId")
            .value(userA.getId().intValue()))
        .andExpect(jsonPath("$[0].receiver", aMapWithSize(3)))
        .andExpect(jsonPath("$[0].receiver.userId")
            .value(userB.getId().intValue()));
        verifyNoInteractions(foodAiService);
    }

    private boolean isSamePair(
            Friendship friendship,
            User firstUser,
            User secondUser) {
        Long requesterId = friendship.getRequester().getId();
        Long receiverId = friendship.getReceiver().getId();

        return (requesterId.equals(firstUser.getId())
                && receiverId.equals(secondUser.getId()))
            || (requesterId.equals(secondUser.getId())
                && receiverId.equals(firstUser.getId()));
    }
}
