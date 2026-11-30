package com.barboya.orders;

import com.barboya.businesses.Business;
import com.barboya.common.ApiException;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.time.Instant;

/** Reglas de los pedidos para mas tarde. */
final class Schedules {

    static final Duration MAX_AHEAD = Duration.ofDays(7);
    private static final Duration DEFAULT_LEAD = Duration.ofMinutes(60);

    private Schedules() {
    }

    /** Anticipacion con la que hay que pedir y con la que se busca domiciliario: el plazo del comercio. */
    static Duration lead(Business business) {
        return business.getMaxDeliveryMinutes() == null
                ? DEFAULT_LEAD : Duration.ofMinutes(business.getMaxDeliveryMinutes());
    }

    static void require(Business business, Instant when, Instant now) {
        if (!business.isScheduledOrders()) {
            throw new ApiException(HttpStatus.CONFLICT, "SCHEDULING_UNAVAILABLE",
                    "Este comercio no recibe pedidos programados");
        }
        if (when.isBefore(now.plus(lead(business))) || when.isAfter(now.plus(MAX_AHEAD))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SCHEDULE",
                    "Programa con al menos " + lead(business).toMinutes()
                            + " minutos de anticipacion y maximo 7 dias");
        }
        if (!business.isOpenAt(when)) {
            throw new ApiException(HttpStatus.CONFLICT, "OUTSIDE_HOURS", "El comercio esta cerrado a esa hora");
        }
    }

    /**
     * Un pedido inmediato se responde en {@code timeout}. Uno programado admite
     * respuesta hasta que ya no alcanzaria el tiempo para cumplirlo.
     */
    static Instant respondBy(Business business, Instant scheduledFor, Instant now, Duration timeout) {
        Instant soon = now.plus(timeout);
        if (scheduledFor == null) {
            return soon;
        }
        Instant latest = scheduledFor.minus(lead(business));
        return latest.isAfter(soon) ? latest : soon;
    }
}
