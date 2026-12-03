package com.example.reactivecommerce.shipment.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.reactivecommerce.shipment.application.ShippingQuoteService;
import com.example.reactivecommerce.shipment.application.ShippingQuoteService.QuoteComparison;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/shipping")
class ShippingController {

    private final ShippingQuoteService quotes;

    ShippingController(ShippingQuoteService quotes) {
        this.quotes = quotes;
    }

    @GetMapping("/quotes")
    Mono<QuoteComparison> quotes(@RequestParam @Positive @Max(70_000) int weightGrams) {
        return quotes.compare(weightGrams);
    }
}
