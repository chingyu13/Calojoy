package com.caljoy.unit.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.caljoy.controller.ReferenceController;
import com.caljoy.model.Location;
import com.caljoy.repository.ActivityReferenceRepository;
import com.caljoy.repository.FoodReferenceRepository;
import com.caljoy.repository.LocationRepository;

@ExtendWith(MockitoExtension.class)
class ReferenceControllerTest {

    @Mock
    private LocationRepository locations;

    @Mock
    private FoodReferenceRepository foods;

    @Mock
    private ActivityReferenceRepository activities;

    @InjectMocks
    private ReferenceController controller;

    @Test
    void locationsReturnsLocations() {

        Location location = new Location();
        location.setCountry("Australia");
        location.setCity("Sydney");

        when(locations.findAllByOrderByCountryAscCityAsc())
            .thenReturn(List.of(location));

        List<?> result = controller.locations();

        assertEquals(1, result.size());
    }
}