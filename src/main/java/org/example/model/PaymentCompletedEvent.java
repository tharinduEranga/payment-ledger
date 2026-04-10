package org.example.model;

import java.util.UUID;

public record PaymentCompletedEvent(
    UUID paymentId,
    String payerAccountId,
    long minorAmount,
    String currency
) {}
