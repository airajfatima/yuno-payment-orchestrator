package com.yuno.payments.engine;

import com.yuno.payments.connector.PaymentProviderConnector;
import com.yuno.payments.exception.RoutingException;
import com.yuno.payments.model.PaymentMethod;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Routing Engine
 *
 * Determines which payment provider to use based on the payment method.
 *
 * Routing rules:
 *   CARD → Provider A
 *   UPI  → Provider B
 *
 * Design: connectors are injected as a list and indexed by name at startup.
 * Adding a new payment method = add routing rule below + add new connector bean.
 * No changes to service layer required.
 */
@Slf4j
@Component
public class RoutingEngine {

    /** Map of providerName → connector, built at startup from Spring beans */
    private final Map<String, PaymentProviderConnector> connectorRegistry;

    /** Hard-coded routing table: PaymentMethod → provider name */
    private static final Map<PaymentMethod, String> ROUTING_TABLE = Map.of(
            PaymentMethod.CARD, "PROVIDER_A",
            PaymentMethod.UPI,  "PROVIDER_B"
    );

    public RoutingEngine(List<PaymentProviderConnector> connectors) {
        this.connectorRegistry = connectors.stream()
                .collect(Collectors.toMap(
                        PaymentProviderConnector::providerName,
                        Function.identity()
                ));
    }

    @PostConstruct
    void logRegisteredProviders() {
        log.info("Routing Engine initialized with providers: {}", connectorRegistry.keySet());
        log.info("Routing table: {}", ROUTING_TABLE);
    }

    /**
     * Returns the connector assigned to handle the given payment method.
     *
     * @throws RoutingException if no provider is configured for the method
     */
    public PaymentProviderConnector route(PaymentMethod method) {
        String providerName = ROUTING_TABLE.get(method);
        if (providerName == null) {
            throw new RoutingException("No routing rule defined for payment method: " + method);
        }

        PaymentProviderConnector connector = connectorRegistry.get(providerName);
        if (connector == null) {
            throw new RoutingException("Provider connector not found for: " + providerName);
        }

        log.debug("Routing {} → {}", method, providerName);
        return connector;
    }

    /**
     * Returns the provider name for a given payment method without fetching the connector.
     * Used for logging and status tracking.
     */
    public String resolveProviderName(PaymentMethod method) {
        return ROUTING_TABLE.getOrDefault(method, "UNKNOWN");
    }
}
