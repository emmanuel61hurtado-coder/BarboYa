package com.barboya.notifications;

import java.io.IOException;

/** Entrega un mensaje al servicio de avisos del navegador. */
public interface PushTransport {

    /** @return codigo HTTP; 404 o 410 significan que la suscripcion ya no existe */
    int send(PushSubscription to, byte[] message) throws IOException, InterruptedException;
}
