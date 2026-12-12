package com.example.micrometer.inventory;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/inventory")
class InventoryController {

    private final InventoryMetrics inventory;

    InventoryController(InventoryMetrics inventory) {
        this.inventory = inventory;
    }

    @GetMapping
    Map<String, Integer> levels() {
        return inventory.levels();
    }

    @PostMapping("/{sku}/restock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void restock(@PathVariable String sku, @RequestParam int units) {
        if (units <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "units must be positive");
        }
        try {
            inventory.restock(sku, units);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }
}
