
package com.caljoy.integration.api;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.caljoy.controller.ReferenceController;
import com.caljoy.model.Location;
import com.caljoy.repository.ActivityReferenceRepository;
import com.caljoy.repository.FoodReferenceRepository;
import com.caljoy.repository.LocationRepository;

@WebMvcTest(ReferenceController.class)
@WithMockUser
class ReferenceControllerApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LocationRepository locations;

    @MockitoBean
    private FoodReferenceRepository foods;

    @MockitoBean
    private ActivityReferenceRepository activities;

    @Test
    void getLocations() throws Exception {

        when(locations.findAllByOrderByCountryAscCityAsc())
            .thenReturn(List.of(
                location(1L, "Australia", "Melbourne", "Australia/Melbourne"),
                location(2L, "Australia", "Sydney", "Australia/Sydney"),
                location(3L, "Indonesia", "Jakarta", "Asia/Jakarta")
            ));

        mockMvc.perform(
            get("/references/locations")
        )
        .andExpect(status().isOk());
    }

    private Location location(
        Long id,
        String country,
        String city,
        String timezone
    ) {
        Location location = new Location();
        location.setCityId(id);
        location.setCountry(country);
        location.setCity(city);
        location.setTimezone(timezone);
        return location;
    }
}

