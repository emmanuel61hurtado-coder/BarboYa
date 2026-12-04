package com.barboya.returns;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ReturnDtos {

    private ReturnDtos() {
    }

    public record Choice(@NotNull UUID itemId, @Min(1) @Max(100) int quantity) {
    }

    public record NewReturn(
            @NotNull OrderReturn.Reason reason,
            @NotBlank @Size(min = 10, max = 500) String detail,
            @NotEmpty @Size(max = 50) List<@Valid Choice> items) {
    }

    public record Note(@NotBlank @Size(min = 10, max = 300) String note) {
    }

    public record Refund(@NotNull OrderReturn.Method method, @Size(max = 80) String reference) {
    }

    public record Line(String name, int quantity, int amountCop) {
    }

    public record Step(OrderReturn.Status status, String note, Instant at) {
    }

    public record ReturnView(
            UUID id, long number, UUID orderId, long orderNumber, OrderReturn.Reason reason, String detail,
            OrderReturn.Status status, int amountCop, String response, OrderReturn.Method refundMethod,
            String refundReference, Instant respondDueAt, Instant refundDueAt, Instant createdAt,
            List<Line> items, List<Step> history) {
    }

    /** Lo que todavia se puede devolver de un producto del pedido. */
    public record Available(UUID itemId, String name, int quantity, int unitPriceCop) {
    }

    /** {@code reasons} vacio: ya no se puede pedir desde aqui. */
    public record OrderReturns(
            List<OrderReturn.Reason> reasons, Instant openUntil, int deliveryFeeCop, List<Available> items,
            List<ReturnView> requests) {
    }

    public record ReturnPage(List<ReturnView> items, int page, int size, long total) {
    }
}
