package com.caljoy.dto;

import com.caljoy.model.Location;

public record LocationResponse(Long cityId, String country, String city, String timezone) {
    public static LocationResponse from(Location location) {
        return new LocationResponse(
            location.getCityId(),
            location.getCountry(),
            location.getCity(),
            location.getTimezone()
        );
    }
}
