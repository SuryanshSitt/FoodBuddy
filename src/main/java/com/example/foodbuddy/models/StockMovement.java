package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "stock_movements", indexes = @Index(name = "idx_stock_movement_batch_time", columnList = "batch_id, created_at"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StockMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private StockBatch batch;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StockMovementKind kind;

    @Column(name = "delta_qty", nullable = false, precision = 16, scale = 3)
    private BigDecimal deltaQty;

    @Column(length = 255)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    private Profile actor;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public StockMovement(StockBatch batch, StockMovementKind kind, BigDecimal deltaQty, String reason, Profile actor) {
        this.batch = batch;
        this.kind = kind;
        this.deltaQty = deltaQty;
        this.reason = reason;
        this.actor = actor;
        this.createdAt = Instant.now();
    }
}
