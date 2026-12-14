package ru.mirea.autosalon.service;

import ru.mirea.autosalon.model.TestDriveStatus;

import java.time.LocalDate;

 










public record RequestFilter(String searchText, TestDriveStatus status, String brand, LocalDate from, LocalDate to,
                            boolean upcomingOnly) {

     
    public static RequestFilter empty() {
        return new RequestFilter(null, null, null, null, null, false);
    }
}
