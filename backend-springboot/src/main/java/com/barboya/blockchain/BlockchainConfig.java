package com.barboya.blockchain;

import com.barboya.config.BlockchainProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "barboya.blockchain.enabled", havingValue = "true")
public class BlockchainConfig {

    BlockchainConfig(BlockchainProperties settings) {
        // Salvaguarda: sin concepto juridico ni auditoria no se escribe en redes publicas
        if (settings.chainId() != BlockchainProperties.LOCAL_CHAIN) {
            throw new IllegalStateException("Solo se admite la red de pruebas local (cadena 31337)");
        }
        if (settings.privateKey().isBlank() || settings.salt().length() < 16
                || !address(settings.orderVerificationAddress()) || !address(settings.reputationAddress())) {
            throw new IllegalStateException("Para activar blockchain define BLOCKCHAIN_PRIVATE_KEY, "
                    + "BLOCKCHAIN_SALT (16+ caracteres) y las direcciones de los contratos");
        }
    }

    @Bean
    ChainGateway chainGateway(BlockchainProperties settings) {
        return new Web3jGateway(settings);
    }

    private static boolean address(String value) {
        return value.matches("^0x[0-9a-fA-F]{40}$");
    }
}
