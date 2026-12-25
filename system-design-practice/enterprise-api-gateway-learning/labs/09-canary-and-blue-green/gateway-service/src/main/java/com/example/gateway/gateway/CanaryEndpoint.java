package com.example.gateway.gateway;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.endpoint.InvalidEndpointRequestException;
import org.springframework.boot.actuate.endpoint.SecurityContext;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.stereotype.Component;

/** GET and POST /actuator/canary on the management port. Access rules: SecurityConfig. */
@Component
@Endpoint(id = "canary")
public class CanaryEndpoint {

    private static final Logger audit = LoggerFactory.getLogger("audit");

    private final CanaryRoutes routes;

    public CanaryEndpoint(CanaryRoutes routes) {
        this.routes = routes;
    }

    @ReadOperation
    public Map<String, Integer> read() {
        return Map.of("weight", routes.weight());
    }

    @WriteOperation
    public Map<String, Integer> change(SecurityContext user, int weight) {
        int before = routes.weight();
        try {
            routes.changeWeight(weight);
        } catch (IllegalArgumentException e) {
            throw new InvalidEndpointRequestException(e.getMessage(), e.getMessage());
        }
        audit.info("Canary weight changed from {} to {} by {}", before, weight,
                user.getPrincipal() == null ? "unknown" : user.getPrincipal().getName());
        return read();
    }
}
