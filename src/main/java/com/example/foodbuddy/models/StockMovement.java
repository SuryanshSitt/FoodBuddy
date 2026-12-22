package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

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

    @Column(nullable = false, length = 20)
    private String kind;

    @Column(name = "delta_qty", nullable = false, precision = 16, scale = 3)
    private BigDecimal deltaQty;

    @Column(length = 255)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    private Profile actor;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private LocalDate previousReceivedOn;
    private LocalDate previousExpiresOn;
    private LocalDate updatedReceivedOn;
    private LocalDate updatedExpiresOn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cooking_session_id")
    private CookingSession cookingSession;

    @Column(precision = 16, scale = 3)
    private BigDecimal remainingAfterCooking;
    private LocalDate expiryAtCooking;

    public StockMovement(StockBatch batch, StockMovementKind kind, BigDecimal deltaQty, String reason, Profile actor) {
        this.batch = batch;
        this.kind = kind.name();
        this.deltaQty = deltaQty;
        this.reason = reason;
        this.actor = actor;
        this.createdAt = Instant.now();
    }

    public StockMovementKind getKind() {
        return StockMovementKind.valueOf(kind);
    }

    public static StockMovement dateEdit(StockBatch batch, LocalDate receivedOn, LocalDate expiresOn,
                                         String reason, Profile actor) {
        StockMovement movement = new StockMovement(batch, StockMovementKind.DATE_EDIT, BigDecimal.ZERO, reason, actor);
        movement.previousReceivedOn = batch.getReceivedOn();
        movement.previousExpiresOn = batch.getExpiresOn();
        movement.updatedReceivedOn = receivedOn;
        movement.updatedExpiresOn = expiresOn;
        return movement;
    }

    public static StockMovement cooking(StockBatch batch, BigDecimal delta, CookingSession session, Profile actor) {
        StockMovement movement = new StockMovement(batch, StockMovementKind.COOKING, delta, "Cooked " + session.getTitle(), actor);
        movement.cookingSession = session;
        movement.remainingAfterCooking = batch.getRemainingQty();
        movement.expiryAtCooking = batch.getExpiresOn();
        return movement;
    }
}
