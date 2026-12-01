package com.barboya.returns;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "order_return_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReturnItem {

    @Id
    private UUID id;
    private UUID returnId;
    private UUID orderItemId;
    private String name;
    private int quantity;
    private int amountCop;

    ReturnItem(UUID returnId, UUID orderItemId, String name, int quantity, int amountCop) {
        this.id = UUID.randomUUID();
        this.returnId = returnId;
        this.orderItemId = orderItemId;
        this.name = name;
        this.quantity = quantity;
        this.amountCop = amountCop;
    }
}
