package com.niz.game.events;

public record HealthChanged(long entityId, int amount, int health, int maxHealth, boolean dead, boolean isPlayer) {}
