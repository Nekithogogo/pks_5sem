package ru.mirea.autosalon.ui;

 




public record Choice<T>(String label, T value) {

    public static <T> Choice<T> any(String label) {
        return new Choice<>(label, null);
    }

    @Override
    public String toString() {
        return label;
    }
}
