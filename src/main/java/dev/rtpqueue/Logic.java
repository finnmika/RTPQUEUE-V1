package dev.rtpqueue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reine Logik ohne Minecraft-Abhängigkeiten. */
public final class Logic {
    private Logic() {}

    public record Segment(String text, int rgb) {}

    private static final Pattern OPPONENT = Pattern.compile(
            "(?i)^[^:>»]*GEGNER\\s+GEFUNDEN\\s*:\\s*(\\.?[A-Za-z0-9_]{3,16})(?![A-Za-z0-9_])");
    private static final Pattern NUMBER = Pattern.compile(
            "(\\d+(?:[.,]\\d+)*)\\s*(?:(mio|mrd|k|m|b)(?![a-zäöü]))?", Pattern.CASE_INSENSITIVE);

    public static String opponent(String message) {
        Matcher m = OPPONENT.matcher(message);
        return m.find() ? m.group(1) : null;
    }

    /** mode: 0 = exakt, 1 = mindestens, 2 = Bereich */
    public static boolean quantityOk(int mode, int count, int min, int max) {
        if (count <= 0) return false;
        return switch (mode) {
            case 0 -> count == min;
            case 1 -> count >= min;
            default -> count >= min && count <= max;
        };
    }

    public static boolean isGreen(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        return g >= 120 && g > r + 40 && g > b + 40;
    }

    public static long greenPrice(List<List<Segment>> lines) {
        Set<Long> found = new LinkedHashSet<>();
        for (List<Segment> line : lines) {
            StringBuilder all = new StringBuilder(), green = new StringBuilder();
            for (Segment s : line) {
                all.append(s.text());
                if (isGreen(s.rgb())) green.append(s.text());
                else green.append(' ');
            }
            // Ignore the seller name so digits in "Finni0512" can never be parsed as a price.
            String allText = all.toString().replaceAll("(?i)finni0512", "");
            String greenText = green.toString().replaceAll("(?i)finni0512", "");
            String lower = allText.toLowerCase(Locale.ROOT);
            if (!(lower.contains("preis") || lower.contains("price") || lower.contains("$") || lower.contains("€"))) continue;
            Matcher m = NUMBER.matcher(greenText);
            while (m.find()) {
                long value = parse(m.group(1), m.group(2));
                if (value > 0) found.add(value);
            }
        }
        return found.stream().mapToLong(Long::longValue).min().orElse(-1);
    }

    private static long parse(String number, String suffix) {
        try {
            if (suffix == null) {
                if (number.matches("\\d{1,3}([.,]\\d{3})+([.,]\\d{1,2})?")) {
                    number = number.replaceFirst("[.,]\\d{1,2}$", "").replaceAll("[.,]", "");
                } else if (number.matches("\\d+([.,]\\d{1,2})?")) {
                    number = number.replaceFirst("[.,]\\d{1,2}$", "");
                } else return -1;
                return Long.parseLong(number);
            }
            long factor = switch (suffix.toLowerCase(Locale.ROOT)) {
                case "k" -> 1_000L;
                case "m", "mio" -> 1_000_000L;
                default -> 1_000_000_000L;
            };
            return new BigDecimal(number.replace(',', '.')).multiply(BigDecimal.valueOf(factor)).longValue();
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
