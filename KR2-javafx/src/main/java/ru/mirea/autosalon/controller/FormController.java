package ru.mirea.autosalon.controller;

 




public interface FormController<R> {

     
    String getTitle();

     




    boolean save();

     
    R getResult();
}
