package org.example.model;

public record PaymentRequest(
    String payerAccountId,
    String payeeAccountId,
    long minorAmount,
    String currency,
    String description
) {}
