package org.example.model;

import java.util.UUID;

public record Payment(
    UUID id,
    String payerAccountId,
    String payeeAccountId,
    long minorAmount,
    String currency,
    String description,
    PaymentStatus status
) {
    public Payment withStatus(PaymentStatus newStatus) {
        return new Payment(id, payerAccountId, payeeAccountId, minorAmount, currency, description, newStatus);
    }
}
