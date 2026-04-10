package org.example.service;

import org.example.client.LedgerClient;
import org.example.client.KafkaProducer;
import org.example.exception.InsufficientBalanceException;
import org.example.model.*;
import org.example.repository.PaymentRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository repository;
    private final LedgerClient ledgerClient;
    private final KafkaProducer kafkaProducer;

    public PaymentService(PaymentRepository repository, LedgerClient ledgerClient, KafkaProducer kafkaProducer) {
        this.repository = repository;
        this.ledgerClient = ledgerClient;
        this.kafkaProducer = kafkaProducer;
    }

    public UUID createPayment(PaymentRequest request) {
        Payment payment = savePendingPayment(request);

        verifySufficientBalance(payment);

        if (executeTransfer(payment)) {
            finalizeSuccessfulPayment(payment);
        } else {
            repository.updateStatus(payment.id(), PaymentStatus.FAILED);
        }

        return payment.id();
    }

    private Payment savePendingPayment(PaymentRequest request) {
        Payment payment = new Payment(
                UUID.randomUUID(), request.payerAccountId(), request.payeeAccountId(),
                request.minorAmount(), request.currency(), request.description(),
                PaymentStatus.PENDING
        );
        repository.save(payment);
        return payment;
    }

    private void verifySufficientBalance(Payment payment) {
        BalanceResponse balance = ledgerClient.getBalance(payment.payerAccountId());

        if (balance.availableBalanceMinorAmount() < payment.minorAmount()) {
            repository.updateStatus(payment.id(), PaymentStatus.FAILED);
            throw new InsufficientBalanceException("Insufficient balance");
        }
    }

    private boolean executeTransfer(Payment payment) {
        try {
            TransferRequest request = new TransferRequest(
                    payment.payerAccountId(), payment.payeeAccountId(),
                    payment.minorAmount(), payment.currency()
            );
            TransferResponse response = ledgerClient.executeTransfer(request);
            //bad request, 404, 500, timout

            return "SUCCESS".equals(response.status());
        } catch (Exception e) {
            return false;
        }
    }

    private void finalizeSuccessfulPayment(Payment payment) {
        repository.updateStatus(payment.id(), PaymentStatus.COMPLETED);

        kafkaProducer.publish(new PaymentCompletedEvent(
                payment.id(), payment.payerAccountId(),
                payment.minorAmount(), payment.currency()
        ));
    }
}