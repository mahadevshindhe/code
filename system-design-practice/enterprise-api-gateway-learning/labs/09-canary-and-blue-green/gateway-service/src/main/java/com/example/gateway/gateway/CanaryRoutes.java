package com.example.gateway.gateway;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.springframework.cloud.gateway.event.RefreshRoutesEvent;
import org.springframework.cloud.gateway.filter.FilterDefinition;
import org.springframework.cloud.gateway.handler.predicate.PredicateDefinition;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

/**
 * Supplies the pricing routes with the current weight. The route IDs become metric labels:
 * "pricing-canary" and "pricing-stable" are compared by the rollout script. Requests forced by
 * a header have their own IDs, so that testers do not influence the comparison.
 */
@Component
public class CanaryRoutes implements RouteDefinitionLocator {

    private final CanaryProperties properties;
    private final ApplicationEventPublisher events;
    // shortcut: kept per instance and lost on restart, store it centrally before running several gateways
    private volatile int weight;

    public CanaryRoutes(CanaryProperties properties, ApplicationEventPublisher events) {
        this.properties = properties;
        this.events = events;
        this.weight = requireValid(properties.weight());
    }

    public int weight() {
        return weight;
    }

    public void changeWeight(int newWeight) {
        weight = requireValid(newWeight);
        events.publishEvent(new RefreshRoutesEvent(this));
    }

    @Override
    public Flux<RouteDefinition> getRouteDefinitions() {
        return Flux.defer(() -> Flux.fromIterable(routes(weight)));
    }

    private List<RouteDefinition> routes(int percent) {
        List<RouteDefinition> routes = new ArrayList<>();
        if (properties.headerOverride()) {
            routes.add(route("pricing-canary-forced", properties.canaryUrl(), 0, "Header=X-Canary, always"));
            routes.add(route("pricing-stable-forced", properties.stableUrl(), 0, "Header=X-Canary, never"));
        }
        if (properties.assignment() == CanaryProperties.Assignment.STICKY) {
            routes.add(route("pricing-canary", properties.canaryUrl(), 10, "CustomerHash=" + percent));
            routes.add(route("pricing-stable", properties.stableUrl(), 11));
        } else {
            routes.add(route("pricing-canary", properties.canaryUrl(), 10, "Weight=pricing, " + percent));
            routes.add(route("pricing-stable", properties.stableUrl(), 10, "Weight=pricing, " + (100 - percent)));
        }
        return routes;
    }

    private static RouteDefinition route(String id, String uri, int order, String... predicates) {
        RouteDefinition route = new RouteDefinition();
        route.setId(id);
        route.setUri(URI.create(uri));
        route.setOrder(order);
        route.getPredicates().add(new PredicateDefinition("Path=/api/v1/prices/**"));
        for (String predicate : predicates) {
            route.getPredicates().add(new PredicateDefinition(predicate));
        }
        route.getFilters().add(new FilterDefinition("StripPrefix=2"));
        return route;
    }

    private static int requireValid(int percent) {
        if (percent < 0 || percent > 100) {
            throw new IllegalArgumentException("The weight must be between 0 and 100.");
        }
        return percent;
    }
}
