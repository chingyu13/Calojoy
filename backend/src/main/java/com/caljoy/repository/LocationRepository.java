package com.caljoy.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.caljoy.model.Location;

public interface LocationRepository extends JpaRepository<Location, Long> {
    List<Location> findAllByOrderByCountryAscCityAsc();
}
