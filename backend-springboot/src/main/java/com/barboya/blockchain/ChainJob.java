package com.barboya.blockchain;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnExpression("${barboya.blockchain.enabled:false} and ${barboya.blockchain.job-enabled:true}")
class ChainJob {

    private final ChainService chain;

    ChainJob(ChainService chain) {
        this.chain = chain;
    }

    @Scheduled(fixedDelayString = "${barboya.blockchain.interval:PT5S}")
    void run() {
        for (int steps = 0; steps < 100 && chain.processNext(); steps++) {
            // Cada paso es una transaccion corta
        }
    }
}
