package com.caljoy.integration.api;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.InvitationController;
import com.caljoy.dto.FriendUserResponse;
import com.caljoy.dto.InvitationCreateRequest;
import com.caljoy.dto.InvitationReplyRequest;
import com.caljoy.dto.InvitationResponse;
import com.caljoy.model.InvitationPhoto;
import com.caljoy.model.User;
import com.caljoy.model.enums.InvitationStatus;
import com.caljoy.model.enums.InvitationType;
import com.caljoy.service.InvitationService;

@WebMvcTest(InvitationController.class)
@Import(CaljoySecurityConfig.class)
class InvitationApiTest {

    private static final long CURRENT_USER_ID = 42L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InvitationService invitationService;

    @Test
    void endpointsNeedSignIn() throws Exception {
        mockMvc.perform(get("/invitations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/invitations/5/photo")).andExpect(status().isUnauthorized());
        verifyNoInteractions(invitationService);
    }

    @Test
    void listReturnsNotesGroupedByStage() throws Exception {
        when(invitationService.getInvitations(CURRENT_USER_ID)).thenReturn(List.of(response()));

        mockMvc.perform(get("/invitations").with(user(currentUser())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].type").value("FOOD"))
            .andExpect(jsonPath("$[0].planDate").value("2026-10-26"))
            .andExpect(jsonPath("$[0].notes.invite").value("I'm paying!"))
            .andExpect(jsonPath("$[0].notes.reply").value("yes"))
            .andExpect(jsonPath("$[0].notes.complete").doesNotExist())
            .andExpect(jsonPath("$[0].requester.email").doesNotExist());
    }

    @Test
    void createAndReplyUseThePrincipal() throws Exception {
        InvitationCreateRequest create = new InvitationCreateRequest(
            73L, InvitationType.FOOD, "beef noodles", LocalDate.of(2026, 10, 26), "I'm paying!");
        when(invitationService.createInvitation(CURRENT_USER_ID, create)).thenReturn(response());
        InvitationReplyRequest reply = new InvitationReplyRequest(InvitationStatus.ACCEPTED, "yes");
        when(invitationService.replyToInvitation(CURRENT_USER_ID, 5L, reply)).thenReturn(response());

        mockMvc.perform(post("/invitations").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"receiverId\":73,\"type\":\"FOOD\",\"title\":\"beef noodles\",\"planDate\":\"2026-10-26\",\"note\":\"I'm paying!\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(5));
        mockMvc.perform(post("/invitations/5/reply").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACCEPTED\",\"note\":\"yes\"}"))
            .andExpect(status().isOk());

        verify(invitationService).createInvitation(CURRENT_USER_ID, create);
        verify(invitationService).replyToInvitation(CURRENT_USER_ID, 5L, reply);
    }

    @Test
    void completeAcceptsMultipartWithOrWithoutPhoto() throws Exception {
        byte[] jpeg = {1, 2, 3};
        when(invitationService.completeInvitation(
                eq(CURRENT_USER_ID), eq(5L), eq("so good"), isNull(), eq(jpeg), eq("image/jpeg")))
            .thenReturn(response());
        when(invitationService.completeInvitation(
                eq(CURRENT_USER_ID), eq(6L), isNull(), eq(9L), isNull(), isNull()))
            .thenReturn(response());

        mockMvc.perform(multipart("/invitations/5/complete").with(csrf())
                .file(new MockMultipartFile("photo", "meal.jpg", "image/jpeg", jpeg))
                .param("note", "so good")
                .with(user(currentUser())))
            .andExpect(status().isOk());
        mockMvc.perform(multipart("/invitations/6/complete").with(csrf())
                .file(new MockMultipartFile("photo", "", "image/jpeg", new byte[0]))
                .param("activityLogId", "9")
                .with(user(currentUser())))
            .andExpect(status().isOk());
    }

    @Test
    void photoIsServedWithItsTypeAndErrorsCarryTheReason() throws Exception {
        InvitationPhoto photo = new InvitationPhoto();
        photo.setInvitationId(5L);
        photo.setContentType("image/png");
        photo.setData(new byte[] {9, 8, 7});
        when(invitationService.getPhoto(CURRENT_USER_ID, 5L)).thenReturn(photo);
        when(invitationService.getPhoto(CURRENT_USER_ID, 6L))
            .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "This invitation is not yours."));
        when(invitationService.getPhoto(CURRENT_USER_ID, 7L))
            .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        when(invitationService.getPhoto(CURRENT_USER_ID, 8L))
            .thenThrow(new ResponseStatusException(HttpStatusCode.valueOf(599), " "));

        mockMvc.perform(get("/invitations/5/photo").with(user(currentUser())))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/png"))
            .andExpect(content().bytes(new byte[] {9, 8, 7}))
            .andExpect(header().string("Cache-Control", "no-cache, private"));
        mockMvc.perform(get("/invitations/6/photo").with(user(currentUser())))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("This invitation is not yours."));
        mockMvc.perform(get("/invitations/7/photo").with(user(currentUser())))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error").value("Request failed."));
        mockMvc.perform(get("/invitations/8/photo").with(user(currentUser())))
            .andExpect(status().isInternalServerError());
    }

    private static InvitationResponse response() {
        return new InvitationResponse(
            5L,
            InvitationType.FOOD,
            "beef noodles",
            LocalDate.of(2026, 10, 26),
            InvitationStatus.ACCEPTED,
            new FriendUserResponse(42L, "Kelvin"),
            new FriendUserResponse(73L, "Winston"),
            new InvitationResponse.Notes("I'm paying!", "yes", null),
            null,
            null,
            false,
            LocalDateTime.of(2026, 10, 26, 9, 0),
            LocalDateTime.of(2026, 10, 26, 9, 5),
            null
        );
    }

    private static User currentUser() {
        User user = new User();
        user.setId(CURRENT_USER_ID);
        user.setUsername("current");
        user.setEmail("current@example.com");
        user.setPassword("encoded");
        return user;
    }
}
