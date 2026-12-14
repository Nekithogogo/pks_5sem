package ru.mirea.autosalon.model;

import java.util.EnumSet;
import java.util.Set;

public enum TestDriveStatus {

    NEW("Новая"),
    CONFIRMED("Подтверждена"),
    COMPLETED("Завершена"),
    CANCELLED("Отменена"),
    NO_SHOW("Неявка клиента");

    private final String displayName;

    TestDriveStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

     
    public boolean isActive() {
        return this == NEW || this == CONFIRMED;
    }

     
    public boolean isFinal() {
        return !isActive();
    }

     
    public Set<TestDriveStatus> getAllowedTransitions() {
        return switch (this) {
            case NEW -> EnumSet.of(CONFIRMED, CANCELLED);
            case CONFIRMED -> EnumSet.of(COMPLETED, NO_SHOW, CANCELLED);
            case COMPLETED, CANCELLED, NO_SHOW -> EnumSet.noneOf(TestDriveStatus.class);
        };
    }

    public boolean canTransitionTo(TestDriveStatus target) {
        return getAllowedTransitions().contains(target);
    }
}
