package org.example.model;

public record BalanceResponse(
    String accountId,
    long availableBalanceMinorAmount,
    String currency
) {}
