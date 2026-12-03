package com.example.reactivecommerce.shipment.application;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.reactivecommerce.shipment.application.CarrierGateway.Quote;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Scatter-gather: asks every carrier at once and answers with whatever arrived within the
 * budget. Total latency is about max(fastest carriers, budget), not the sum. One slow or
 * broken carrier costs at most the budget and never fails the whole request.
 */
@Service
public class ShippingQuoteService {

    public record QuoteComparison(List<Quote> quotes, List<String> unavailable) {
    }

    private record Outcome(String carrier, Quote quote) {
    }

    private static final Logger log = LoggerFactory.getLogger(ShippingQuoteService.class);
    private static final Duration PER_CARRIER_BUDGET = Duration.ofMillis(800);

    private final CarrierGateway carriers;
    private final List<String> carrierNames;

    public ShippingQuoteService(CarrierGateway carriers, @Value("${shipping.carriers:fastship,parcelco}") List<String> carrierNames) {
        this.carriers = carriers;
        this.carrierNames = List.copyOf(carrierNames);
    }

    public Mono<QuoteComparison> compare(int weightGrams) {
        return Flux.fromIterable(carrierNames)
                .flatMap(name -> carriers.quote(name, weightGrams)
                        .timeout(PER_CARRIER_BUDGET)
                        .map(q -> new Outcome(name, q))
                        .onErrorResume(e -> {
                            log.info("Carrier {} gave no quote: {}", name, e.toString());
                            return Mono.just(new Outcome(name, null)); // a failure is data here, not an error
                        }))
                .collectList()
                .map(outcomes -> new QuoteComparison(
                        outcomes.stream().filter(o -> o.quote() != null).map(Outcome::quote)
                                .sorted(Comparator.comparing((Quote q) -> q.price().amount())).toList(),
                        outcomes.stream().filter(o -> o.quote() == null).map(Outcome::carrier).sorted().toList()));
    }
}
