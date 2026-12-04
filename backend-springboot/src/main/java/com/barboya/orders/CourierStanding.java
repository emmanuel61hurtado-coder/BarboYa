package com.barboya.orders;

import java.util.UUID;

/**
 * Si un domiciliario ve los pedidos nuevos de inmediato. Quien tiene una
 * calificacion baja los ve poco despues; la regla se le muestra y puede pedir
 * que una persona la revise.
 */
public interface CourierStanding {

    boolean seesOffersFirst(UUID courierId);
}
