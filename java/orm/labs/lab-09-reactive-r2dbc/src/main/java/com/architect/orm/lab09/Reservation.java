package com.architect.orm.lab09;

import org.springframework.data.annotation.Id;

/** Refers to its item by id: Spring Data R2DBC maps no associations. */
public record Reservation(@Id Long id, Long stockItemId, int quantity) {
}
