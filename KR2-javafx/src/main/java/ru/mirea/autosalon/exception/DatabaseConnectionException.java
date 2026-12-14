package ru.mirea.autosalon.exception;

 



public class DatabaseConnectionException extends DataAccessException {

    public DatabaseConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
