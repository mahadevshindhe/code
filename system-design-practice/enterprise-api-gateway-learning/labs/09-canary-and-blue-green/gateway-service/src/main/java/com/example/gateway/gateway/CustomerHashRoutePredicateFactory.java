package com.example.gateway.gateway;

import java.util.List;
import java.util.function.Predicate;

import org.springframework.cloud.gateway.handler.predicate.AbstractRoutePredicateFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

/** Exercise 7: a customer stays on one version, and a growing weight only ever adds customers. */
@Component
public class CustomerHashRoutePredicateFactory
        extends AbstractRoutePredicateFactory<CustomerHashRoutePredicateFactory.Config> {

    public static class Config {

        private int percent;

        public int getPercent() {
            return percent;
        }

        public void setPercent(int percent) {
            this.percent = percent;
        }
    }

    public CustomerHashRoutePredicateFactory() {
        super(Config.class);
    }

    @Override
    public List<String> shortcutFieldOrder() {
        return List.of("percent");
    }

    @Override
    public Predicate<ServerWebExchange> apply(Config config) {
        return exchange -> {
            String customer = exchange.getRequest().getHeaders().getFirst("X-Customer-Id");
            return customer != null && bucket(customer) < config.getPercent();
        };
    }

    /** 0 to 99. The multiplication spreads similar IDs such as c-1 and c-2. */
    static int bucket(String customer) {
        int hash = customer.hashCode() * 0x9E3779B9;
        return Math.floorMod(hash ^ (hash >>> 16), 100);
    }
}
