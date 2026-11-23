package com.caljoy.integration.api;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.FriendshipController;
import com.caljoy.dto.FriendUserResponse;
import com.caljoy.dto.FriendshipCreateRequest;
import com.caljoy.dto.FriendshipDecisionRequest;
import com.caljoy.dto.FriendshipResponse;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.service.FriendshipService;

@WebMvcTest(FriendshipController.class)
@Import(CaljoySecurityConfig.class)
class FriendshipApiTest {

    private static final long CURRENT_USER_ID = 42L;
    private static final long OTHER_USER_ID = 73L;
    private static final long FRIENDSHIP_ID = 101L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FriendshipService friendshipService;

    @Test
    void unauthenticatedFriendshipEndpointsReturnUnauthorized() throws Exception {
        mockMvc.perform(get("/friendships"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/friendships").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"receiverId\":73}"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/friendships/101/response").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACCEPTED\"}"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(friendshipService);
    }

    @Test
    void getFriendshipsUsesAuthenticatedUserIdAndReturnsSafeArrayShape()
            throws Exception {
        FriendshipResponse response = response(FriendshipStatus.PENDING);
        when(friendshipService.getFriendships(CURRENT_USER_ID))
            .thenReturn(List.of(response));

        mockMvc.perform(get("/friendships").with(user(currentUser())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0]", aMapWithSize(4)))
            .andExpect(jsonPath("$[0].id").value("101"))
            .andExpect(jsonPath("$[0].status").value("PENDING"))
            .andExpect(jsonPath("$[0].requester", aMapWithSize(3)))
            .andExpect(jsonPath("$[0].requester.userId").value(42))
            .andExpect(jsonPath("$[0].requester.name").value("Current User"))
            .andExpect(jsonPath("$[0].receiver", aMapWithSize(3)))
            .andExpect(jsonPath("$[0].receiver.userId").value(73))
            .andExpect(jsonPath("$[0].receiver.name").value("Other User"))
            .andExpect(jsonPath("$[0].requester.email").doesNotExist())
            .andExpect(jsonPath("$[0].requester.username").doesNotExist())
            .andExpect(jsonPath("$[0].requester.password").doesNotExist())
            .andExpect(jsonPath("$[0].requester.mobile").doesNotExist())
            .andExpect(jsonPath("$[0].requester.dateOfBirth").doesNotExist())
            .andExpect(jsonPath("$[0].requester.bioGender").doesNotExist())
            .andExpect(jsonPath("$[0].requester.heightCm").doesNotExist())
            .andExpect(jsonPath("$[0].requester.weightKg").doesNotExist())
            .andExpect(jsonPath("$[0].requester.city").doesNotExist())
            .andExpect(jsonPath("$[0].requester.nutritionTarget").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.email").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.username").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.password").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.mobile").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.dateOfBirth").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.bioGender").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.heightCm").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.weightKg").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.city").doesNotExist())
            .andExpect(jsonPath("$[0].receiver.nutritionTarget").doesNotExist());

        verify(friendshipService).getFriendships(CURRENT_USER_ID);
    }

    @Test
    void createFriendRequestUsesPrincipalIdentityAndReturnsPendingWithOk()
            throws Exception {
        FriendshipCreateRequest request = new FriendshipCreateRequest(OTHER_USER_ID);
        when(friendshipService.createFriendRequest(CURRENT_USER_ID, request))
            .thenReturn(response(FriendshipStatus.PENDING));

        mockMvc.perform(post("/friendships").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"receiverId\":73,\"requesterId\":999}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value("101"))
            .andExpect(jsonPath("$.requester.userId").value(42))
            .andExpect(jsonPath("$.receiver.userId").value(73))
            .andExpect(jsonPath("$.status").value("PENDING"));

        verify(friendshipService).createFriendRequest(CURRENT_USER_ID, request);
    }

    @Test
    void createFriendRequestReturnsAcceptedReverseResultWithOk()
            throws Exception {
        FriendshipCreateRequest request = new FriendshipCreateRequest(OTHER_USER_ID);
        when(friendshipService.createFriendRequest(CURRENT_USER_ID, request))
            .thenReturn(response(FriendshipStatus.ACCEPTED));

        mockMvc.perform(post("/friendships").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"receiverId\":73}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACCEPTED"));

        verify(friendshipService).createFriendRequest(CURRENT_USER_ID, request);
    }

    @Test
    void createFriendRequestPropagatesSelfRequestBadRequest() throws Exception {
        FriendshipCreateRequest request = new FriendshipCreateRequest(CURRENT_USER_ID);
        when(friendshipService.createFriendRequest(CURRENT_USER_ID, request))
            .thenThrow(new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "You cannot send a friend request to yourself."
            ));

        mockMvc.perform(post("/friendships").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"receiverId\":42}"))
            .andExpect(status().isBadRequest());

        verify(friendshipService).createFriendRequest(CURRENT_USER_ID, request);
    }

    @Test
    void createFriendRequestPropagatesDuplicateConflict() throws Exception {
        FriendshipCreateRequest request = new FriendshipCreateRequest(OTHER_USER_ID);
        when(friendshipService.createFriendRequest(CURRENT_USER_ID, request))
            .thenThrow(new ResponseStatusException(
                HttpStatus.CONFLICT,
                "A friend request is already pending."
            ));

        mockMvc.perform(post("/friendships").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"receiverId\":73}"))
            .andExpect(status().isConflict());

        verify(friendshipService).createFriendRequest(CURRENT_USER_ID, request);
    }

    @Test
    void createFriendRequestRejectsMissingReceiverIdBeforeCallingService()
            throws Exception {
        mockMvc.perform(post("/friendships").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(friendshipService);
    }

    @Test
    void createFriendRequestRejectsNonPositiveReceiverIdBeforeCallingService()
            throws Exception {
        mockMvc.perform(post("/friendships").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"receiverId\":0}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(friendshipService);
    }

    @Test
    void acceptFriendRequestUsesPrincipalAndReturnsOk() throws Exception {
        FriendshipDecisionRequest request = new FriendshipDecisionRequest(
            FriendshipStatus.ACCEPTED
        );
        when(friendshipService.respondToFriendRequest(
                CURRENT_USER_ID,
                FRIENDSHIP_ID,
                request))
            .thenReturn(response(FriendshipStatus.ACCEPTED));

        mockMvc.perform(post("/friendships/101/response").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACCEPTED\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value("101"))
            .andExpect(jsonPath("$.status").value("ACCEPTED"));

        verify(friendshipService).respondToFriendRequest(
            CURRENT_USER_ID,
            FRIENDSHIP_ID,
            request
        );
    }

    @Test
    void rejectFriendRequestUsesPrincipalAndReturnsOk() throws Exception {
        FriendshipDecisionRequest request = new FriendshipDecisionRequest(
            FriendshipStatus.REJECTED
        );
        when(friendshipService.respondToFriendRequest(
                CURRENT_USER_ID,
                FRIENDSHIP_ID,
                request))
            .thenReturn(response(FriendshipStatus.REJECTED));

        mockMvc.perform(post("/friendships/101/response").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"REJECTED\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("REJECTED"));

        verify(friendshipService).respondToFriendRequest(
            CURRENT_USER_ID,
            FRIENDSHIP_ID,
            request
        );
    }

    @Test
    void respondToFriendRequestRejectsMissingStatusBeforeCallingService()
            throws Exception {
        mockMvc.perform(post("/friendships/101/response").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(friendshipService);
    }

    @Test
    void respondToFriendRequestPropagatesInvalidDecisionBadRequest()
            throws Exception {
        FriendshipDecisionRequest request = new FriendshipDecisionRequest(
            FriendshipStatus.PENDING
        );
        when(friendshipService.respondToFriendRequest(
                CURRENT_USER_ID,
                FRIENDSHIP_ID,
                request))
            .thenThrow(new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Friend requests can only be accepted or rejected."
            ));

        mockMvc.perform(post("/friendships/101/response").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PENDING\"}"))
            .andExpect(status().isBadRequest());

        verify(friendshipService).respondToFriendRequest(
            CURRENT_USER_ID,
            FRIENDSHIP_ID,
            request
        );
    }

    @Test
    void respondToFriendRequestPropagatesReceiverOnlyForbidden()
            throws Exception {
        FriendshipDecisionRequest request = new FriendshipDecisionRequest(
            FriendshipStatus.ACCEPTED
        );
        when(friendshipService.respondToFriendRequest(
                CURRENT_USER_ID,
                FRIENDSHIP_ID,
                request))
            .thenThrow(new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Only the receiver can respond to this friend request."
            ));

        mockMvc.perform(post("/friendships/101/response").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACCEPTED\"}"))
            .andExpect(status().isForbidden());

        verify(friendshipService).respondToFriendRequest(
            CURRENT_USER_ID,
            FRIENDSHIP_ID,
            request
        );
    }

    @Test
    void respondToFriendRequestPropagatesNotFound() throws Exception {
        FriendshipDecisionRequest request = new FriendshipDecisionRequest(
            FriendshipStatus.ACCEPTED
        );
        when(friendshipService.respondToFriendRequest(
                CURRENT_USER_ID,
                FRIENDSHIP_ID,
                request))
            .thenThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Friend request not found."
            ));

        mockMvc.perform(post("/friendships/101/response").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACCEPTED\"}"))
            .andExpect(status().isNotFound());

        verify(friendshipService).respondToFriendRequest(
            CURRENT_USER_ID,
            FRIENDSHIP_ID,
            request
        );
    }

    @Test
    void respondToFriendRequestPropagatesConflict() throws Exception {
        FriendshipDecisionRequest request = new FriendshipDecisionRequest(
            FriendshipStatus.ACCEPTED
        );
        when(friendshipService.respondToFriendRequest(
                CURRENT_USER_ID,
                FRIENDSHIP_ID,
                request))
            .thenThrow(new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This friend request has already been resolved."
            ));

        mockMvc.perform(post("/friendships/101/response").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACCEPTED\"}"))
            .andExpect(status().isConflict());

        verify(friendshipService).respondToFriendRequest(
            CURRENT_USER_ID,
            FRIENDSHIP_ID,
            request
        );
    }

    private User currentUser() {
        User user = new User();
        user.setId(CURRENT_USER_ID);
        user.setEmail("current@example.com");
        user.setUsername("current-user");
        user.setName("Current User");
        user.setMobile("0400000000");
        user.setPassword("{noop}secret");
        return user;
    }

    private FriendshipResponse response(FriendshipStatus status) {
        return new FriendshipResponse(
            Long.toString(FRIENDSHIP_ID),
            new FriendUserResponse(CURRENT_USER_ID, "Current User"),
            new FriendUserResponse(OTHER_USER_ID, "Other User"),
            status
        );
    }
}
