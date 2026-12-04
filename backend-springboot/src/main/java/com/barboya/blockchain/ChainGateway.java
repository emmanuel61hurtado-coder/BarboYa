package com.barboya.blockchain;

import java.util.Optional;

/** Lo que la aplicacion necesita de la cadena. */
public interface ChainGateway {

    /** @return identificador de la transaccion enviada */
    String send(ChainAnchor anchor) throws Exception;

    /** Vacio mientras no este en un bloque; falso si la cadena la rechazo. */
    Optional<Boolean> result(String txHash) throws Exception;

    /** Si la cadena ya refleja lo que se queria registrar, aunque no se haya visto la respuesta. */
    boolean alreadyRecorded(ChainAnchor anchor) throws Exception;
}
