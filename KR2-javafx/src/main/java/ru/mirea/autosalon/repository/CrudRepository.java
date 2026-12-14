package ru.mirea.autosalon.repository;

import ru.mirea.autosalon.model.BaseEntity;

import java.util.List;
import java.util.Optional;

 








public interface CrudRepository<T extends BaseEntity> {

     
    T save(T entity);

     
    boolean update(T entity);

    Optional<T> findById(long id);

    List<T> findAll();

     
    boolean deleteById(long id);
}
