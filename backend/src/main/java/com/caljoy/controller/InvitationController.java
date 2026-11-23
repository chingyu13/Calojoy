package com.caljoy.controller;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.InvitationCreateRequest;
import com.caljoy.dto.InvitationReplyRequest;
import com.caljoy.dto.InvitationResponse;
import com.caljoy.model.InvitationPhoto;
import com.caljoy.model.User;
import com.caljoy.service.InvitationService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/invitations")
public class InvitationController {

    private final InvitationService invitationService;

    public InvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    // Sent and received invitations from the last 10 days, newest first
    @GetMapping
    public List<InvitationResponse> getInvitations(
            @AuthenticationPrincipal User user) {
        return invitationService.getInvitations(user.getId());
    }

    @PostMapping
    public InvitationResponse createInvitation(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody InvitationCreateRequest request) {
        return invitationService.createInvitation(user.getId(), request);
    }

    @PostMapping("/{id}/reply")
    public InvitationResponse replyToInvitation(
            @AuthenticationPrincipal User user,
            @PathVariable Long id,
            @Valid @RequestBody InvitationReplyRequest request) {
        return invitationService.replyToInvitation(user.getId(), id, request);
    }

    // multipart/form-data: optional note, activityLogId and photo
    @PostMapping("/{id}/complete")
    public InvitationResponse completeInvitation(
            @AuthenticationPrincipal User user,
            @PathVariable Long id,
            @RequestParam(required = false) String note,
            @RequestParam(required = false) Long activityLogId,
            @RequestParam(required = false) MultipartFile photo) throws IOException {
        boolean hasPhoto = photo != null && !photo.isEmpty();
        return invitationService.completeInvitation(
            user.getId(),
            id,
            note,
            activityLogId,
            hasPhoto ? photo.getBytes() : null,
            hasPhoto ? photo.getContentType() : null
        );
    }

    @GetMapping("/{id}/photo")
    public ResponseEntity<byte[]> getPhoto(
            @AuthenticationPrincipal User user,
            @PathVariable Long id) {
        InvitationPhoto photo = invitationService.getPhoto(user.getId(), id);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(photo.getContentType()))
            .cacheControl(CacheControl.noCache().cachePrivate())
            .body(photo.getData());
    }

    // Same shape as FoodController so the frontend can show the reason
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handle(ResponseStatusException error) {
        HttpStatus status = HttpStatus.resolve(error.getStatusCode().value());
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String message = error.getReason() == null || error.getReason().isBlank()
            ? "Request failed."
            : error.getReason();
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
