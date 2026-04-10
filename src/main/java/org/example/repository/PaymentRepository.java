package org.example.repository;

import org.example.model.Payment;
import org.example.model.PaymentStatus;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class PaymentRepository {
    private final Map<UUID, Payment> database = new ConcurrentHashMap<>();

    public void save(Payment payment) {
        database.put(payment.id(), payment);
    }

    public Optional<Payment> findById(UUID id) {
        return Optional.ofNullable(database.get(id));
    }

    public java.util.Collection<Payment> findAll() {
        return database.values();
    }

    public void updateStatus(UUID id, PaymentStatus status) {
        Payment existing = database.get(id);
        if (existing != null) {
            database.put(id, existing.withStatus(status));
        }
    }
}
