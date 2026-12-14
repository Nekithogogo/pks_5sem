package ru.mirea.autosalon.repository;

import ru.mirea.autosalon.model.TestDriveRequest;

import java.time.LocalDate;
import java.util.List;

 


public interface TestDriveRequestRepository extends CrudRepository<TestDriveRequest> {

    List<TestDriveRequest> findByClientId(long clientId);

    List<TestDriveRequest> findByCarId(long carId);

     
    List<TestDriveRequest> searchByClientName(String namePart);

     
    List<TestDriveRequest> searchByClientPhone(String phonePart);

     
    List<TestDriveRequest> searchByCar(String brandOrModelPart);

     
    List<TestDriveRequest> findByDate(LocalDate date);
}
