package com.caljoy.service;

import java.util.Map;

/**
 * Profile-picture options unlocked by level (docs/business_logic/7_Level.md).
 * The frontend shows the same table in avatarRewards.ts, so keep both in step.
 *
 * An avatar is "mood:tone:x,y" (format checked by AvatarRequest):
 *   mood - a preset expression, or "x" + 8 base-36 dials from the face creator
 *   tone - a preset colour, "#rrggbb", or "rainbow"
 *   x,y  - where the eyes look; "0,0" is straight ahead
 */
public final class AvatarRules {

    static final int FACE_CREATOR_LEVEL = 4;
    static final int OWN_COLOUR_LEVEL = 5;
    static final int LOOK_LEVEL = 5;
    static final int RAINBOW_LEVEL = 6;

    private static final Map<String, Integer> MOOD_LEVEL = Map.of(
        "calm", 1, "curious", 1, "excited", 1,
        "proud", 3, "surprised", 3,
        "focused", 4, "tired", 4, "anxious", 4, "sad", 4, "sleepy", 4
    );

    private static final Map<String, Integer> TONE_LEVEL = Map.of(
        "yellow", 1, "coral", 2, "mint", 2, "pink", 4, "blue", 4, "purple", 4
    );

    private AvatarRules() {
    }

    /** The level {@code avatar} needs, when that is above {@code level}; otherwise 0. */
    public static int levelNeeded(String avatar, int level) {
        String[] parts = avatar.split(":");
        int needed = Math.max(moodLevel(parts[0]), Math.max(toneLevel(parts[1]), lookLevel(parts[2])));
        return needed > level ? needed : 0;
    }

    static int moodLevel(String mood) {
        return mood.startsWith("x") ? FACE_CREATOR_LEVEL : MOOD_LEVEL.getOrDefault(mood, Integer.MAX_VALUE);
    }

    static int toneLevel(String tone) {
        if (tone.equals("rainbow")) {
            return RAINBOW_LEVEL;
        }
        return tone.startsWith("#") ? OWN_COLOUR_LEVEL : TONE_LEVEL.getOrDefault(tone, Integer.MAX_VALUE);
    }

    static int lookLevel(String look) {
        String[] xy = look.split(",");
        boolean ahead = Double.parseDouble(xy[0]) == 0 && Double.parseDouble(xy[1]) == 0;
        return ahead ? 1 : LOOK_LEVEL;
    }
}
