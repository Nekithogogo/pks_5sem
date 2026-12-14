package ru.mirea.autosalon.exception;

 



public class DataAccessException extends AutosalonException {

    public DataAccessException(String message) {
        super(message);
    }

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
