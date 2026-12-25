package com.example.gateway.payment;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@TestPropertySource(properties = {
        "lab.reconciliation.minimum-age=0s",
        "lab.reconciliation.interval=1h"}) // the tests call the job themselves
class PaymentFlowTest extends DatabaseTest {

    @Autowired
    ReconciliationJob reconciliation;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void stubs() {
        stubs.stubFor(get("/v2/orders/1001").willReturn(okJson(
                "{\"id\":\"1001\",\"status\":\"CONFIRMED\",\"total\":{\"value\":\"42.50\",\"currency\":\"GBP\"}}")));
        provider("{\"status\":\"CAPTURED\"}");
    }

    @Test
    void repeatedPaymentIsChargedOnce() {
        String key = key();
        MvcTestResult first = pay(key, "42.50");
        MvcTestResult second = pay(key, "42.5");

        assertThat(first).hasStatus(201).bodyJson().extractingPath("$.status").isEqualTo("CAPTURED");
        assertThat(second).hasStatus(201);
        assertThat(second.getResponse().getHeader("Location")).isEqualTo(first.getResponse().getHeader("Location"));
        stubs.verify(1, postRequestedFor(urlEqualTo("/charges")));
    }

    @Test
    void fiftyParallelRequestsAreChargedOnce() throws Exception {
        stubs.stubFor(post("/charges").willReturn(okJson("{\"status\":\"CAPTURED\"}").withFixedDelay(300)));
        String key = key();
        try (ExecutorService executor = Executors.newFixedThreadPool(50)) {
            List<Future<Integer>> results = IntStream.range(0, 50)
                    .mapToObj(i -> executor.submit(() -> pay(key, "42.50").getResponse().getStatus())).toList();
            for (Future<Integer> result : results) {
                assertThat(result.get()).isIn(201, 409);
            }
        }
        stubs.verify(1, postRequestedFor(urlEqualTo("/charges")));
    }

    @Test
    void keyReuseWithADifferentAmountIsRejected() {
        String key = key();
        pay(key, "42.50");
        assertThat(pay(key, "99.00")).hasStatus(422);
        stubs.verify(1, postRequestedFor(urlEqualTo("/charges")));
    }

    @Test
    void theAmountMustMatchTheOrder() {
        assertThat(pay(key(), "0.01")).hasStatus(422);
        stubs.verify(0, postRequestedFor(urlEqualTo("/charges")));
    }

    @Test
    void anUnknownResultIsPendingUntilItIsReconciled() {
        stubs.stubFor(post("/charges").willReturn(okJson("{}").withFixedDelay(2500))); // provider timeout is 2 s
        String key = key();

        MvcTestResult pending = pay(key, "42.50");
        assertThat(pending).hasStatus(202).bodyJson().extractingPath("$.status").isEqualTo("PENDING");
        assertThat(pay(key, "42.50")).as("repeating returns the same pending payment").hasStatus(202);
        stubs.verify(1, postRequestedFor(urlEqualTo("/charges")));

        String id = idOf(pending);
        stubs.stubFor(get("/charges/" + id).willReturn(okJson("{\"status\":\"CAPTURED\"}")));
        reconciliation.reconcile();

        assertThat(find(id, TestTokens.ALICE)).hasStatusOk().bodyJson().extractingPath("$.status").isEqualTo("CAPTURED");
        assertThat(jdbc.sql("select status || ':' || source from payment_audit where payment_id = :id order by id")
                .param("id", id).query(String.class).list())
                .containsExactly("PENDING:request", "CAPTURED:reconciliation");
    }

    @Test
    void aChargeTheProviderNeverReceivedFails() {
        stubs.stubFor(post("/charges").willReturn(serverError()));
        String id = idOf(pay(key(), "42.50"));
        reconciliation.reconcile(); // WireMock answers 404 for the unknown reference
        assertThat(find(id, TestTokens.ALICE)).bodyJson().extractingPath("$.status").isEqualTo("FAILED");
    }

    @Test
    void anotherCustomersPaymentLooksMissing() {
        String id = idOf(pay(key(), "42.50"));
        assertThat(find(id, TestTokens.BOB)).hasStatus(404);
    }

    @Test
    void settlementsAreForMerchants() {
        pay(key(), "42.50");
        assertThat(mvc.get().uri("/settlements").header("Authorization", bearer(TestTokens.ALICE, "customer")))
                .hasStatus(403);
        assertThat(mvc.get().uri("/settlements").header("Authorization", bearer(TestTokens.CAROL, "merchant")))
                .hasStatusOk().bodyJson().extractingPath("$[0].currency").isEqualTo("GBP");
    }

    @Test
    void invalidRequestsAreRejectedBeforeAnythingIsStored() {
        assertThat(pay("short", "42.50")).hasStatus(400);
        assertThat(pay(key(), "-1")).hasStatus(400);
        assertThat(mvc.post().uri("/payments").header("Authorization", bearer(TestTokens.ALICE, "customer"))
                .contentType(MediaType.APPLICATION_JSON).content(body("42.50"))).hasStatus(400);
    }

    @Test
    void theAuditTrailCannotBeChanged() {
        pay(key(), "42.50");
        assertThatThrownBy(() -> jdbc.sql("delete from payment_audit").update())
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
    }

    private void provider(String response) {
        stubs.stubFor(post("/charges").willReturn(okJson(response)));
    }

    private MvcTestResult pay(String key, String amount) {
        return mvc.post().uri("/payments").header("Authorization", bearer(TestTokens.ALICE, "customer"))
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body(amount)).exchange();
    }

    private MvcTestResult find(String id, String subject) {
        return mvc.get().uri("/payments/" + id).header("Authorization", bearer(subject, "customer")).exchange();
    }

    private static String body(String amount) {
        return "{\"orderId\":\"1001\",\"amount\":{\"value\":\"" + amount + "\",\"currency\":\"GBP\"}}";
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private static String idOf(MvcTestResult result) {
        String location = result.getResponse().getHeader("Location");
        return location.substring(location.lastIndexOf('/') + 1);
    }
}
