package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.StockDtos;
import com.example.foodbuddy.services.StockService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/stock")
public class StockController {
    private final StockService stock;

    public StockController(StockService stock) {
        this.stock = stock;
    }

    @PostMapping("/batches")
    @ResponseStatus(HttpStatus.CREATED)
    public StockDtos.Batch receive(Principal principal, @Valid @RequestBody StockDtos.Receipt request) {
        return stock.receive(principal.getName(), request);
    }

    @GetMapping
    public StockDtos.StockPage<StockDtos.Summary> list(Principal principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return stock.list(principal.getName(), page, size);
    }

    @GetMapping("/batches")
    public StockDtos.StockPage<StockDtos.Batch> listBatches(Principal principal,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return stock.listBatches(principal.getName(), page, size);
    }

    @GetMapping("/batches/{id}")
    public StockDtos.Batch getBatch(Principal principal, @PathVariable Long id) {
        return stock.getBatch(principal.getName(), id);
    }
}
