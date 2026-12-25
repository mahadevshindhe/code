package com.example.gateway.gateway;

import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "lab.quota.store=memory")
class InMemoryQuotaTest extends AbstractQuotaTest {
}
