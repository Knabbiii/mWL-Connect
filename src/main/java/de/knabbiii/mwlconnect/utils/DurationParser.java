package de.knabbiii.mwlconnect.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DurationParser {
    private static final Pattern COMPONENT = Pattern.compile("(\\d+(?:\\.\\d+)?)[dDhHmMsS]");

    private DurationParser() {
    }

    public static long parseMillis(String value) {
        if (value == null || value.isBlank()) {
            return -1L;
        }

        String input = value.trim();
        try {
            if (input.matches("\\d+(?:\\.\\d+)?")) {
                return new BigDecimal(input)
                        .multiply(BigDecimal.valueOf(60_000L))
                        .longValueExact();
            }

            Matcher matcher = COMPONENT.matcher(input);
            long durationMs = 0L;
            int position = 0;
            boolean foundComponent = false;
            while (matcher.find()) {
                if (!input.substring(position, matcher.start()).isBlank()) {
                    return -1L;
                }

                BigDecimal amount = new BigDecimal(matcher.group(1));
                char unit = Character.toLowerCase(matcher.group().charAt(matcher.group().length() - 1));
                long multiplier = switch (unit) {
                    case 'd' -> 86_400_000L;
                    case 'h' -> 3_600_000L;
                    case 'm' -> 60_000L;
                    case 's' -> 1_000L;
                    default -> throw new IllegalStateException("Unsupported duration unit: " + unit);
                };
                durationMs = Math.addExact(durationMs, amount.multiply(BigDecimal.valueOf(multiplier))
                        .setScale(0, RoundingMode.DOWN)
                        .longValueExact());
                position = matcher.end();
                foundComponent = true;
            }

            return foundComponent && input.substring(position).isBlank() ? durationMs : -1L;
        } catch (ArithmeticException | NumberFormatException exception) {
            return -1L;
        }
    }

    public static String formatDiscordTimestamp(long epochMilli) {
        if (epochMilli <= 0) {
            return null;
        }
        long epochSeconds = epochMilli / 1000L;
        return "<t:" + epochSeconds + ":f> (<t:" + epochSeconds + ":R>)";
    }

    public static String formatDiscordTimestamp(long epochMilli, String style) {
        if (epochMilli <= 0) {
            return null;
        }
        long epochSeconds = epochMilli / 1000L;
        return "<t:" + epochSeconds + ":" + style + ">";
    }
}
