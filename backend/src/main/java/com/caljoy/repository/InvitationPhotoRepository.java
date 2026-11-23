package com.caljoy.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.caljoy.model.InvitationPhoto;

public interface InvitationPhotoRepository extends JpaRepository<InvitationPhoto, Long> {

    @Modifying
    @Query("DELETE FROM InvitationPhoto p WHERE p.invitationId IN :ids")
    int deleteByInvitationIds(@Param("ids") List<Long> ids);
}
