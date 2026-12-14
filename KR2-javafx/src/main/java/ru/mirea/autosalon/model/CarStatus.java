package ru.mirea.autosalon.model;

 



public enum CarStatus {

    AVAILABLE("В наличии"),
    IN_SERVICE("На обслуживании"),
    SOLD("Продан");

    private final String displayName;

    CarStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

     
    public boolean isAvailableForTestDrive() {
        return this == AVAILABLE;
    }
}
