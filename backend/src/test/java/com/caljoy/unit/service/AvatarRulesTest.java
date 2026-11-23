package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.caljoy.service.AvatarRules;

class AvatarRulesTest {

    @Test
    void levelNeededIsTheHighestLockedPart() {
        assertEquals(0, AvatarRules.levelNeeded("x0123abcz:#a1b2c3:0.5,0", 5));
        assertEquals(5, AvatarRules.levelNeeded("x0123abcz:#a1b2c3:0.5,0", 4));
        assertEquals(6, AvatarRules.levelNeeded("calm:rainbow:0,0", 1));
        assertEquals(0, AvatarRules.levelNeeded("calm:yellow:-0,0.0", 1));
    }
}
