package org.example.model;

public record TransferRequest(
    String fromAccountId,
    String toAccountId,
    long minorAmount,
    String currency
) {}
