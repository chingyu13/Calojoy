package com.caljoy.repository;

import com.caljoy.model.ActivityReference;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ActivityReferenceRepository extends JpaRepository<ActivityReference, Long> {
    List<ActivityReference> findAllByOrderByActivityNameAsc();
}
