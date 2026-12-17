package ru.mirea.autosalon.exception;

public class InputClosedException extends AutosalonException {
    public InputClosedException() {
        super("Поток ввода закрыт");
    }

    public InputClosedException(Throwable cause) {
        super("Поток ввода закрыт", cause);
    }
}
