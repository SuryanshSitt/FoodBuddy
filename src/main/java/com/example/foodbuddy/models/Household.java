package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "households")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Household {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 100)
    private String timezone;

    @Column(nullable = false, unique = true, length = 36)
    private String joinId;

    public Household(String name, String timezone) {
        this.name = name;
        this.timezone = timezone;
        regenerateJoinId();
    }

    public void regenerateJoinId() {
        joinId = UUID.randomUUID().toString();
    }

    public void changeTimezone(String timezone) {
        this.timezone = timezone;
    }
}
