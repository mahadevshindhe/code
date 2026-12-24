package com.sysdesign.warehouse;

import java.time.LocalDate;

/** One row of the fact table. */
public record Sale(LocalDate day, String customer, String region, String product, long cents) {

    /** Size in a simple row format: 4-byte date, UTF-8 strings (ASCII here), 8-byte amount. */
    int rowBytes() {
        return 4 + customer.length() + region.length() + product.length() + 8;
    }
}
