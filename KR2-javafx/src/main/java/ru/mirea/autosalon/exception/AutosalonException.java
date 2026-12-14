package ru.mirea.autosalon.exception;

 




public class AutosalonException extends RuntimeException {

    public AutosalonException(String message) {
        super(message);
    }

    public AutosalonException(String message, Throwable cause) {
        super(message, cause);
    }
}
