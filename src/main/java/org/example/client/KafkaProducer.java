package org.example.client;

import org.example.model.PaymentCompletedEvent;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class KafkaProducer {
    private static final Logger logger = LoggerFactory.getLogger(KafkaProducer.class);

    public void publish(PaymentCompletedEvent event) {
        logger.info("[KAFKA_MOCK] Published PaymentCompletedEvent to topic 'payment.events': {}", event);
    }
}
