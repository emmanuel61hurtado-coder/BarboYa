package com.barboya.blockchain;

import com.barboya.config.BlockchainProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Web3j contra los contratos desplegados en una red local de Hardhat. Se ejecuta
 * con {@code scripts/probar-blockchain.sh}.
 */
@EnabledIfEnvironmentVariable(named = "BARBOYA_CHAIN_RPC", matches = "http.*")
class ChainLocalNetworkTest {

    private final ChainGateway chain = new Web3jGateway(new BlockchainProperties(true,
            System.getenv("BARBOYA_CHAIN_RPC"), BlockchainProperties.LOCAL_CHAIN,
            System.getenv("BARBOYA_CHAIN_KEY"), "sal-de-prueba-0123456789",
            System.getenv("BARBOYA_CHAIN_VERIFICATION"), System.getenv("BARBOYA_CHAIN_REPUTATION")));
    private final ChainHashes hashes = new ChainHashes("sal-" + UUID.randomUUID());

    private void apply(ChainAnchor anchor) throws Exception {
        assertThat(chain.alreadyRecorded(anchor)).isFalse();
        String tx = chain.send(anchor);
        for (int i = 0; i < 50 && chain.result(tx).isEmpty(); i++) {
            Thread.sleep(100);
        }
        assertThat(chain.result(tx)).contains(true);
        assertThat(chain.alreadyRecorded(anchor)).isTrue();
    }

    @Test
    void aDeliveryIsRecordedOnceOnTheContract() throws Exception {
        UUID order = UUID.randomUUID();
        ChainAnchor anchor = new ChainAnchor(ChainAnchor.Kind.ORDER_DELIVERED, order, hashes.order(order),
                hashes.delivery(order, 12000, Instant.now()), null, null, Instant.now());

        apply(anchor);

        assertThatThrownBy(() -> chain.send(anchor)).hasMessageContaining("revert");
    }

    @Test
    void aRatingAndItsHidingReachTheRegistry() throws Exception {
        UUID rating = UUID.randomUUID();
        apply(new ChainAnchor(ChainAnchor.Kind.RATING, rating, hashes.rating(rating),
                hashes.subject("BUSINESS", UUID.randomUUID()), 5, null, Instant.now()));
        ChainAnchor hidden = new ChainAnchor(ChainAnchor.Kind.RATING_VISIBILITY, rating, hashes.rating(rating),
                null, null, false, Instant.now());

        assertThat(chain.alreadyRecorded(hidden)).isFalse();
        String tx = chain.send(hidden);
        for (int i = 0; i < 50 && chain.result(tx).isEmpty(); i++) {
            Thread.sleep(100);
        }
        assertThat(chain.alreadyRecorded(hidden)).isTrue();
    }
}
