package com.caljoy.dto;

import com.caljoy.model.ActivityReference;

public record ActivityReferenceResponse(
    Long id,
    String name,
    String detail1Name,
    String detail1Unit,
    double detail1PointPerUnit,
    double detail1MaxScoredValue,
    String detail2Name,
    String detail2Unit,
    double detail2PointPerUnit,
    double detail2MaxScoredValue
) {
    public static ActivityReferenceResponse from(ActivityReference activity) {
        return new ActivityReferenceResponse(
            activity.getId(),
            activity.getActivityName(),
            activity.getDetail1Name(),
            activity.getDetail1Unit(),
            activity.getDetail1PointPerUnit(),
            activity.getDetail1MaxScoredValue(),
            activity.getDetail2Name(),
            activity.getDetail2Unit(),
            activity.getDetail2PointPerUnit(),
            activity.getDetail2MaxScoredValue()
        );
    }
}
