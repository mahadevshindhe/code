package com.sysdesign.urlshortener;

import io.lettuce.core.ClientOptions.DisconnectedBehavior;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class UrlShortenerApplication {

    public static void main(String[] args) {
        SpringApplication.run(UrlShortenerApplication.class, args);
    }

    /** By default Lettuce queues commands while disconnected, so every redirect would wait for the timeout. */
    @Bean
    LettuceClientOptionsBuilderCustomizer failFastWhenRedisIsDown() {
        return options -> options.disconnectedBehavior(DisconnectedBehavior.REJECT_COMMANDS);
    }
}
