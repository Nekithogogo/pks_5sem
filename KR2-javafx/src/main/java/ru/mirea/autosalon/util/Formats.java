package ru.mirea.autosalon.util;

import java.math.BigDecimal;
import java.text.Collator;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Comparator;
import java.util.Locale;

public final class Formats {
    public static final Locale RUSSIAN = Locale.forLanguageTag("ru-RU");

    public static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT);

    public static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd.MM.uuuu HH:mm").withResolverStyle(ResolverStyle.STRICT);

    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private Formats() {
    }

    public static String date(LocalDate value) {
        return value == null ? "" : DATE.format(value);
    }

    public static String dateTime(LocalDateTime value) {
        return value == null ? "" : DATE_TIME.format(value);
    }

    public static String time(LocalDateTime value) {
        return value == null ? "" : TIME.format(value);
    }

    public static String money(BigDecimal value) {
        if (value == null) {
            return "";
        }
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(RUSSIAN);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat("#,##0.##", symbols).format(value);
    }

    public static String decimal(double value) {
        return String.format(RUSSIAN, "%.1f", value);
    }

    public static String orDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    public static String plural(long number, String one, String few, String many) {
        long lastTwoDigits = Math.abs(number) % 100;
        if (lastTwoDigits >= 11 && lastTwoDigits <= 14) {
            return many;
        }
        return switch ((int) (lastTwoDigits % 10)) {
            case 1 -> one;
            case 2, 3, 4 -> few;
            default -> many;
        };
    }

    public static Comparator<String> russianOrder() {
        Collator collator = Collator.getInstance(RUSSIAN);
        return collator::compare;
    }
}
