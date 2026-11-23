package com.caljoy.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "location")
public class Location {

    @Id
    @Column(name = "city_id")
    private Long cityId;

    @Column(name = "country", nullable = false, length = 50)
    private String country;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    @Column(name = "timezone", nullable = false, length = 100)
    private String timezone;
}
