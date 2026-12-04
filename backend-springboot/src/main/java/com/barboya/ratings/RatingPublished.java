package com.barboya.ratings;

import java.util.UUID;

/** Una calificacion se creo o cambio de visibilidad. */
public record RatingPublished(UUID ratingId, Rating.Target target, UUID targetId, int stars, boolean created,
                              boolean counted) {
}
