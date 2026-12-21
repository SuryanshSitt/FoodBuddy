package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "stock_batches", check = @CheckConstraint(name = "ck_stock_batch_nonnegative", constraint = "remaining_qty >= 0"),
        indexes = @Index(name = "idx_stock_batch_ingredient_expiry", columnList = "ingredient_id, expires_on, id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockBatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private Ingredient ingredient;

    @Column(name = "received_on", nullable = false)
    private LocalDate receivedOn;

    @Column(name = "expires_on")
    private LocalDate expiresOn;

    @Column(name = "remaining_qty", nullable = false, precision = 16, scale = 3)
    private BigDecimal remainingQty;

    public StockBatch(Ingredient ingredient, LocalDate receivedOn, LocalDate expiresOn, BigDecimal quantity) {
        this.ingredient = ingredient;
        this.receivedOn = receivedOn;
        this.expiresOn = expiresOn;
        this.remainingQty = quantity;
    }

    public boolean isExpired(LocalDate today) {
        return expiresOn != null && expiresOn.isBefore(today);
    }

    public BigDecimal changeBalance(BigDecimal quantity) {
        BigDecimal difference = quantity.subtract(remainingQty);
        remainingQty = quantity;
        return difference;
    }

    public void changeDates(LocalDate receivedOn, LocalDate expiresOn) {
        this.receivedOn = receivedOn;
        this.expiresOn = expiresOn;
    }
}
