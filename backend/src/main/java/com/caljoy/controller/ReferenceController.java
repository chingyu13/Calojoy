package com.caljoy.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.caljoy.dto.ActivityReferenceResponse;
import com.caljoy.dto.FoodReferenceResponse;
import com.caljoy.dto.LocationResponse;
import com.caljoy.repository.ActivityReferenceRepository;
import com.caljoy.repository.FoodReferenceRepository;
import com.caljoy.repository.LocationRepository;

@RestController
@RequestMapping("/references")
public class ReferenceController {
    private final LocationRepository locations;
    private final FoodReferenceRepository foods;
    private final ActivityReferenceRepository activities;

    public ReferenceController(
            LocationRepository locations,
            FoodReferenceRepository foods,
            ActivityReferenceRepository activities) {
        this.locations = locations;
        this.foods = foods;
        this.activities = activities;
    }

    @GetMapping("/locations")
    public List<LocationResponse> locations() {
        return locations.findAllByOrderByCountryAscCityAsc().stream()
            .map(LocationResponse::from)
            .toList();
    }

    @GetMapping("/foods")
    public List<FoodReferenceResponse> foods() {
        return foods.findAllByOrderByFoodNameAsc().stream()
            .map(FoodReferenceResponse::from)
            .toList();
    }

    @GetMapping("/activities")
    public List<ActivityReferenceResponse> activities() {
        return activities.findAllByOrderByActivityNameAsc().stream()
            .map(ActivityReferenceResponse::from)
            .toList();
    }
}
