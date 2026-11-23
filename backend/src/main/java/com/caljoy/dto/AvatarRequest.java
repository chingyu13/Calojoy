package com.caljoy.dto;

import jakarta.validation.constraints.Pattern;

// The creature profile picture: "mood:tone:lookX,lookY", e.g. "curious:mint:0.5,-0.25".
// mood is a preset or "x" + 8 face-creator dials; tone is a preset, "#rrggbb" or "rainbow".
// Which parts a user may pick depends on their level (service/AvatarRules).
// Null or blank goes back to the default face.
public record AvatarRequest(
    @Pattern(
        regexp = "^(calm|curious|surprised|focused|excited|proud|tired|anxious|sad|sleepy|x[0-9a-z]{8})"
            + ":(yellow|coral|pink|mint|blue|purple|rainbow|#[0-9a-fA-F]{6})"
            + ":-?[01](\\.\\d{1,2})?,-?[01](\\.\\d{1,2})?$",
        message = "Choose a face, a colour and where it looks."
    )
    String avatar
) {}
