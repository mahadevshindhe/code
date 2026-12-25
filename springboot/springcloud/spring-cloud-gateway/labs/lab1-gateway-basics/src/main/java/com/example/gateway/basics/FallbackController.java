package com.example.gateway.basics;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class FallbackController {

    // All methods: the forward keeps the original request's HTTP method.
    @RequestMapping("/circuitbreakerfallback")
    String fallback() {
        return "This is a fallback";
    }

}
