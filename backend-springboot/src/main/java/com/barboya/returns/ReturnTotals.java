package com.barboya.returns;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Cuanto se ha reintegrado, para los reportes. */
@Component
@Transactional(readOnly = true)
public class ReturnTotals {

    private final OrderReturnRepository returns;

    ReturnTotals(OrderReturnRepository returns) {
        this.returns = returns;
    }

    /** Reintegros confirmados en el periodo; {@code merchantId} nulo suma los de todos. */
    public long refundedBy(UUID merchantId, Instant from, Instant to) {
        return merchantId == null ? returns.confirmedTotal(from, to) : returns.confirmedTotal(merchantId, from, to);
    }
}
