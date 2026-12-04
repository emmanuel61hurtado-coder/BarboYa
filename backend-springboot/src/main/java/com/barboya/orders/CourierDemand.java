package com.barboya.orders;

import com.barboya.businesses.DemandSignal;
import com.barboya.config.DeliveryProperties;
import com.barboya.couriers.CourierPresenceRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.EnumSet;

@Component
class CourierDemand implements DemandSignal {

    private final OrderRepository orders;
    private final CourierPresenceRepository presence;
    private final DeliveryProperties settings;
    private final Clock clock;

    CourierDemand(OrderRepository orders, CourierPresenceRepository presence, DeliveryProperties settings,
                  Clock clock) {
        this.orders = orders;
        this.presence = presence;
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean high(int minWaiting) {
        long waiting = orders.countByFulfillmentAndCourierIdIsNullAndScheduledForIsNullAndStatusIn(
                CustomerOrder.Fulfillment.COURIER, EnumSet.of(OrderStatus.PREPARING, OrderStatus.READY));
        if (waiting < minWaiting) {
            return false;
        }
        long online = presence.countByOnlineTrueAndSeenAtAfter(clock.instant().minus(settings.locationMaxAge()));
        long busy = orders.countByCourierIdIsNotNullAndStatusIn(OrderStatus.ACTIVE);
        return waiting > Math.max(0, online - busy);
    }
}
