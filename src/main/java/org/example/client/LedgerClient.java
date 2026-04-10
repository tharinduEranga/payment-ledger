package org.example.client;

import org.example.model.BalanceResponse;
import org.example.model.TransferRequest;
import org.example.model.TransferResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class LedgerClient {
    private final RestClient restClient;

    public LedgerClient(@Value("${ledger.url:http://localhost:8081}") String ledgerUrl) {
        this.restClient = RestClient.builder().baseUrl(ledgerUrl).build();
    }

    public BalanceResponse getBalance(String accountId) {
        return restClient.get()
                .uri("/api/ledger/accounts/{accountId}/balance", accountId)
                .retrieve()
                .body(BalanceResponse.class);
    }

    public TransferResponse executeTransfer(TransferRequest request) {
        return restClient.post()
                .uri("/api/ledger/transfers")
                .body(request)
                .retrieve()
                .body(TransferResponse.class);
    }
}
