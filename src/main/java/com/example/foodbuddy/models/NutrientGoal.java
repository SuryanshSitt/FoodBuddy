package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "nutrient_goals", uniqueConstraints = @UniqueConstraint(
        name = "uk_goal_profile_date", columnNames = {"profile_id", "effective_date"}),
        check = @CheckConstraint(name = "ck_goal_positive_targets", constraint =
                "(protein is null or protein > 0) and (carbohydrate is null or carbohydrate > 0) and (fat is null or fat > 0)"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NutrientGoal {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profile_id", nullable = false)
    private Profile profile;

    @Column(name = "effective_date", nullable = false, updatable = false)
    private LocalDate effectiveDate;

    @Column(precision = 16, scale = 3)
    private BigDecimal protein;
    @Column(precision = 16, scale = 3)
    private BigDecimal carbohydrate;
    @Column(precision = 16, scale = 3)
    private BigDecimal fat;

    public NutrientGoal(Profile profile, LocalDate effectiveDate, BigDecimal protein, BigDecimal carbohydrate, BigDecimal fat) {
        this.profile = profile;
        this.effectiveDate = effectiveDate;
        update(protein, carbohydrate, fat);
    }

    public void update(BigDecimal protein, BigDecimal carbohydrate, BigDecimal fat) {
        this.protein = protein;
        this.carbohydrate = carbohydrate;
        this.fat = fat;
    }
}
