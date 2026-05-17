package com.yuno.payments.engine;

import com.yuno.payments.connector.PaymentProviderConnector;
import com.yuno.payments.connector.ProviderAConnector;
import com.yuno.payments.connector.ProviderBConnector;
import com.yuno.payments.exception.RoutingException;
import com.yuno.payments.model.PaymentMethod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

/**
 * Unit Tests — RoutingEngine
 *
 * Classification: Sanity + Regression
 * Tests routing decisions without Spring context (fast, pure unit tests).
 */
@DisplayName("RoutingEngine Unit Tests")
class RoutingEngineTest {

    private RoutingEngine routingEngine;
    private ProviderAConnector providerA;
    private ProviderBConnector providerB;

    @BeforeEach
    void setUp() {
        providerA = new ProviderAConnector();
        providerB = new ProviderBConnector();
        routingEngine = new RoutingEngine(List.of(providerA, providerB));
    }

    // ─── Sanity Tests ──────────────────────────────────────────────────────

    @Test
    @DisplayName("[SANITY] CARD payment should route to Provider A")
    void cardShouldRouteToProviderA() {
        PaymentProviderConnector connector = routingEngine.route(PaymentMethod.CARD);
        assertThat(connector.providerName()).isEqualTo("PROVIDER_A");
    }

    @Test
    @DisplayName("[SANITY] UPI payment should route to Provider B")
    void upiShouldRouteToProviderB() {
        PaymentProviderConnector connector = routingEngine.route(PaymentMethod.UPI);
        assertThat(connector.providerName()).isEqualTo("PROVIDER_B");
    }

    // ─── Regression Tests ─────────────────────────────────────────────────

    @Test
    @DisplayName("[REGRESSION] resolveProviderName returns correct name for CARD")
    void resolveProviderNameForCard() {
        assertThat(routingEngine.resolveProviderName(PaymentMethod.CARD)).isEqualTo("PROVIDER_A");
    }

    @Test
    @DisplayName("[REGRESSION] resolveProviderName returns correct name for UPI")
    void resolveProviderNameForUpi() {
        assertThat(routingEngine.resolveProviderName(PaymentMethod.UPI)).isEqualTo("PROVIDER_B");
    }

    @Test
    @DisplayName("[REGRESSION] Routing with no matching connector throws RoutingException")
    void missingConnectorThrowsRoutingException() {
        // Engine with empty connector list — no provider registered
        RoutingEngine emptyEngine = new RoutingEngine(List.of());
        assertThatThrownBy(() -> emptyEngine.route(PaymentMethod.CARD))
                .isInstanceOf(RoutingException.class)
                .hasMessageContaining("PROVIDER_A");
    }

    @Test
    @DisplayName("[REGRESSION] Routing table is consistent — both methods covered")
    void allPaymentMethodsHaveRoutes() {
        for (PaymentMethod method : PaymentMethod.values()) {
            assertThatCode(() -> routingEngine.route(method))
                    .as("Payment method %s should have a route", method)
                    .doesNotThrowAnyException();
        }
    }
}
