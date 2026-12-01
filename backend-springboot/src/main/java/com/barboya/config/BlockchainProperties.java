package com.barboya.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Constancias en cadena de bloques. La clave privada y la sal llegan por variables
 * de entorno; nunca se escriben en el codigo ni en la base.
 */
@ConfigurationProperties(prefix = "barboya.blockchain")
public record BlockchainProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("http://127.0.0.1:8545") String rpcUrl,
        @DefaultValue("31337") long chainId,
        @DefaultValue("") String privateKey,
        @DefaultValue("") String salt,
        @DefaultValue("") String orderVerificationAddress,
        @DefaultValue("") String reputationAddress) {

    /** Cadena local de Hardhat. */
    public static final long LOCAL_CHAIN = 31337;

    @Override
    public String toString() {
        return "BlockchainProperties[enabled=" + enabled + ", chainId=" + chainId + "]";
    }
}
