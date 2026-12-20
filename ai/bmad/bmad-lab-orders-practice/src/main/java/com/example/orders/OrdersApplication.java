package com.example.orders;

import java.time.Clock;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.config.MeterFilter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class OrdersApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrdersApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** One timer per endpoint: Actuator adds up the percentiles of separate statuses, which gives a wrong OKR-2. */
    @Bean
    MeterFilter oneTimerPerEndpoint() {
        return new MeterFilter() {
            @Override
            public Meter.Id map(Meter.Id id) {
                return id.getName().equals("http.server.requests")
                        ? id.replaceTags(Tags.of("method", id.getTag("method"), "uri", id.getTag("uri")))
                        : id;
            }
        };
    }
}
