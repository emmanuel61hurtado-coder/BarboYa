package com.barboya.ratings;

import com.barboya.config.DeliveryProperties;
import com.barboya.orders.CourierStanding;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Quien tiene pocas calificaciones no pierde prioridad: aun no hay con que juzgar. */
@Component
class RatingStanding implements CourierStanding {

    private final RatingRepository ratings;
    private final DeliveryProperties settings;

    RatingStanding(RatingRepository ratings, DeliveryProperties settings) {
        this.ratings = ratings;
        this.settings = settings;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean seesOffersFirst(UUID courierId) {
        return ratings.totals(Rating.Target.COURIER, List.of(courierId)).stream()
                .noneMatch(t -> t.getCount() >= settings.priorityMinRatings()
                        && t.getAverage() < settings.priorityMinRating());
    }
}
