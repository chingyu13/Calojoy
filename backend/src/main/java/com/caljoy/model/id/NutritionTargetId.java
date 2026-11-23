package com.caljoy.model.id;
import java.io.Serializable;
import java.time.LocalDateTime;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@EqualsAndHashCode
public class NutritionTargetId implements Serializable {

    private Long userId;

    private LocalDateTime calculatedAt;
}