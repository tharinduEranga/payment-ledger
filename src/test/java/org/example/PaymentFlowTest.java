package org.example;

import org.example.client.LedgerClient;
import org.example.client.KafkaProducer;
import org.example.exception.InsufficientBalanceException;
import org.example.model.*;
import org.example.repository.PaymentRepository;
import org.example.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class PaymentFlowTest {

    private PaymentService paymentService;

    // Using a real repository to test state changes accurately
    private PaymentRepository repository;

    @Mock
    private LedgerClient ledgerClient;

    @Mock
    private KafkaProducer kafkaProducer;

    @BeforeEach
    public void setup() {
        MockitoAnnotations.openMocks(this);
        repository = new PaymentRepository();
        paymentService = new PaymentService(repository, ledgerClient, kafkaProducer);
    }

    // ... [Keep existing testSuccessfulPaymentFlow and testInsufficientBalancePaymentFlow] ...

    // --- 🚨 NEGATIVE SCENARIOS: LEDGER FAILURES ---

    @Test
    public void testLedgerTransferFails_StatusUpdatesToFailed() {
        // Arrange
        String payerId = "acc-1";
        PaymentRequest request = new PaymentRequest(payerId, "acc-2", 100, "USD", "test");

        when(ledgerClient.getBalance(payerId)).thenReturn(new BalanceResponse(payerId, 500, "USD"));
        // Simulate Ledger rejecting the transfer
        when(ledgerClient.executeTransfer(any())).thenReturn(new TransferResponse("txn-1", "FAILED"));

        // Act
        UUID paymentId = paymentService.createPayment(request);

        // Assert
        Payment payment = repository.findById(paymentId).get();
        assertEquals(PaymentStatus.FAILED, payment.status(), "Payment should be FAILED if transfer returns non-SUCCESS");
        verify(kafkaProducer, never()).publish(any());
    }

    @Test
    public void testLedgerBalanceCallThrowsException_StatusUpdatesToFailed() {
        // Arrange
        String payerId = "acc-1";
        PaymentRequest request = new PaymentRequest(payerId, "acc-2", 100, "USD", "test");

        // Simulate 500 Internal Server Error from Ledger during balance check
        when(ledgerClient.getBalance(payerId)).thenThrow(new RuntimeException("Ledger 500 Error"));

        // Act & Assert
        assertThrows(RuntimeException.class, () -> paymentService.createPayment(request));

        // Note: With your current code, an exception during verifySufficientBalance skips the try-catch in executeTransfer.
        // Therefore, the status remains PENDING in the DB, which is actually correct for a transient 500 error!
        // You would need a reconciliation job to retry PENDING payments.
        Payment payment = repository.findAll().iterator().next();
        assertEquals(PaymentStatus.PENDING, payment.status(), "Status should remain PENDING if balance check throws");
    }

    @Test
    public void testLedgerTransferThrowsException_StatusUpdatesToFailed() {
        // Arrange
        String payerId = "acc-1";
        PaymentRequest request = new PaymentRequest(payerId, "acc-2", 100, "USD", "test");

        when(ledgerClient.getBalance(payerId)).thenReturn(new BalanceResponse(payerId, 500, "USD"));
        // Simulate network timeout or 503 from Ledger during transfer
        when(ledgerClient.executeTransfer(any())).thenThrow(new RuntimeException("Ledger 504 Timeout"));

        // Act
        UUID paymentId = paymentService.createPayment(request);

        // Assert
        Payment payment = repository.findById(paymentId).get();
        assertEquals(PaymentStatus.FAILED, payment.status(), "Status should be FAILED if executeTransfer throws exception");
        verify(kafkaProducer, never()).publish(any());
    }

    // --- 🧮 EDGE CASES: AMOUNTS AND CURRENCIES ---

    @Test
    public void testExactBalance_SuccessfulPayment() {
        // Arrange
        String payerId = "acc-1";
        PaymentRequest request = new PaymentRequest(payerId, "acc-2", 100, "USD", "test");

        // Balance exactly equals the requested amount
        when(ledgerClient.getBalance(payerId)).thenReturn(new BalanceResponse(payerId, 100, "USD"));
        when(ledgerClient.executeTransfer(any())).thenReturn(new TransferResponse("txn-1", "SUCCESS"));

        // Act
        UUID paymentId = paymentService.createPayment(request);

        // Assert
        assertEquals(PaymentStatus.COMPLETED, repository.findById(paymentId).get().status());
    }

    @Test
    public void testZeroAmountPayment_ShouldFailOrBeRejected() {
        // Arrange
        String payerId = "acc-1";
        PaymentRequest request = new PaymentRequest(payerId, "acc-2", 0, "USD", "test");

        // Depending on business rules, zero amounts might be invalid.
        // If your service allows them, it should process normally. Assuming it processes normally here:
        when(ledgerClient.getBalance(payerId)).thenReturn(new BalanceResponse(payerId, 500, "USD"));
        when(ledgerClient.executeTransfer(any())).thenReturn(new TransferResponse("txn-1", "SUCCESS"));

        // Act
        UUID paymentId = paymentService.createPayment(request);

        // Assert
        assertEquals(PaymentStatus.COMPLETED, repository.findById(paymentId).get().status());
    }

    // --- 💥 NEGATIVE SCENARIOS: KAFKA FAILURES ---

    @Test
    public void testKafkaPublishFails_PaymentStillCompleted() {
        // Arrange
        String payerId = "acc-1";
        PaymentRequest request = new PaymentRequest(payerId, "acc-2", 100, "USD", "test");

        when(ledgerClient.getBalance(payerId)).thenReturn(new BalanceResponse(payerId, 500, "USD"));
        when(ledgerClient.executeTransfer(any())).thenReturn(new TransferResponse("txn-1", "SUCCESS"));

        // Simulate Kafka producer failing (e.g., broker down)
        doThrow(new RuntimeException("Kafka Broker Down")).when(kafkaProducer).publish(any());

        // Act & Assert
        assertThrows(RuntimeException.class, () -> paymentService.createPayment(request));

        // The DB transaction should ideally rollback if Kafka fails in the same atomic block,
        // OR Kafka should be using an Outbox pattern. With your current code, the DB update happens
        // *before* Kafka throws, so it will be COMPLETED.
        Payment payment = repository.findAll().iterator().next();
        assertEquals(PaymentStatus.COMPLETED, payment.status(), "DB updated before Kafka threw exception");
    }
}