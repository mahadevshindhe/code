package com.example.reactivecommerce.simulator;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.netty.DisposableServer;

/** Runs the simulator inside the app process in dev ({@code simulator.enabled=true}); never in prod. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("simulator.enabled")
class PartnerSimulatorConfiguration {

    @Bean(destroyMethod = "disposeNow")
    DisposableServer partnerSimulator(@Value("${simulator.port:8089}") int port) {
        return PartnerSimulator.start(port);
    }
}
