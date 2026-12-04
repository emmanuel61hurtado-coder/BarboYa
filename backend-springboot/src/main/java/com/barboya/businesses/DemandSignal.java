package com.barboya.businesses;

/** Si ahora hay mas pedidos esperando domiciliario que domiciliarios libres. */
public interface DemandSignal {

    boolean high(int minWaiting);
}
