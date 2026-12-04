package com.barboya.businesses;

import com.barboya.common.ApiException;
import com.barboya.common.Geo;
import com.barboya.config.DeliveryProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Tarifa de un domiciliario de BarboYa: base mas valor por kilometro y, si hay,
 * recargos que el comprador ve antes de confirmar. Siempre a la centena.
 */
@Component
public class DeliveryPricing {

    public record Quote(double distanceKm, int feeCop, int baseCop, List<DeliverySurcharges.Applied> surcharges) {
    }

    private final DeliveryProperties settings;
    private final DeliverySurchargesRepository surcharges;
    private final DemandSignal demand;
    private final Clock clock;

    public DeliveryPricing(DeliveryProperties settings, DeliverySurchargesRepository surcharges, DemandSignal demand,
                           Clock clock) {
        this.settings = settings;
        this.surcharges = surcharges;
        this.demand = demand;
        this.clock = clock;
    }

    /** @param scheduledFor hora elegida, o null si es para ya */
    public Quote quote(Business business, Geo.Point destination, Instant scheduledFor) {
        if (!business.isCourierDeliveryEnabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "FULFILLMENT_UNAVAILABLE",
                    "El comercio no ofrece esa forma de entrega");
        }
        double km = Geo.round(Geo.distanceKm(
                new Geo.Point(business.getLatitude(), business.getLongitude()), destination));
        if (km > settings.maxDistanceKm()) {
            throw new ApiException(HttpStatus.CONFLICT, "OUT_OF_RANGE",
                    "La direccion esta fuera del area de entrega de este comercio");
        }
        int base = settings.baseFeeCop() + (int) Math.round(km * settings.perKmCop() / 100.0) * 100;
        DeliverySurcharges rules = surcharges.findById(DeliverySurcharges.ID).orElseThrow();
        boolean immediate = scheduledFor == null;
        boolean busy = immediate && rules.getDemandPercent() > 0 && demand.high(rules.getDemandMinWaiting());
        var applied = rules.applying(immediate ? clock.instant() : scheduledFor, immediate, busy);
        int percent = Math.min(DeliverySurcharges.MAX_TOTAL_PERCENT,
                applied.stream().mapToInt(DeliverySurcharges.Applied::percent).sum());
        int fee = (int) Math.round(base * (100 + percent) / 10000.0) * 100;
        return new Quote(km, fee, base, applied);
    }
}
