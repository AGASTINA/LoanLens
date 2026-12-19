package com.newgen.los.config;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public final class BusinessClock {
    private volatile LocalDate businessDate;
    private final boolean simulationEnabled;

    public BusinessClock(LocalDate businessDate) {
        this(businessDate, false);
    }

    public BusinessClock(LocalDate businessDate, boolean simulationEnabled) {
        this.businessDate = businessDate;
        this.simulationEnabled = simulationEnabled;
    }

    public LocalDate today() {
        LocalDate configuredDate = businessDate;
        return configuredDate == null ? LocalDate.now() : configuredDate;
    }

    public LocalDateTime now() {
        LocalDate configuredDate = businessDate;
        return configuredDate == null ? LocalDateTime.now() : LocalDateTime.of(configuredDate, LocalTime.now());
    }

    public boolean simulationEnabled() {
        return simulationEnabled;
    }

    public void setSimulationDate(LocalDate date) {
        if (!simulationEnabled) {
            throw new IllegalStateException("Business-date simulation is disabled outside an isolated demo database");
        }
        businessDate = date;
    }
}
