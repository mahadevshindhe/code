package com.examples.concurrency.lab07;

import java.math.BigDecimal;

/** Lab 07: a slow remote dependency. */
@FunctionalInterface
public interface QuoteService {
    BigDecimal quote(String sku) throws Exception;
}
