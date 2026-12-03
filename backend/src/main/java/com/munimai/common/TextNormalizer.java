package com.munimai.common;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class TextNormalizer {

    private TextNormalizer() {
    }

    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    public static String normalizePhone(String value) {
        if (value == null) {
            return "";
        }
        String digits = value.replaceAll("[^0-9]", "");
        if (digits.length() > 10) {
            digits = digits.substring(digits.length() - 10);
        }
        return digits;
    }

    public static String asciiDigits(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder result = new StringBuilder(value.length());
        for (char character : value.toCharArray()) {
            if (character >= '\u0966' && character <= '\u096F') {
                result.append((char) ('0' + (character - '\u0966')));
            } else {
                result.append(character);
            }
        }
        return result.toString();
    }

    public static String titleCase(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        Set<String> smallWords = Set.of("ka", "ki", "ke", "of", "and", "the");
        String[] words = value.trim().split("\\s+");
        StringBuilder builder = new StringBuilder();
        for (String word : words) {
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            if (word.chars().allMatch(Character::isDigit)) {
                builder.append(word);
            } else if (smallWords.contains(word.toLowerCase(Locale.ROOT))) {
                builder.append(word.toLowerCase(Locale.ROOT));
            } else {
                builder.append(Character.toUpperCase(word.charAt(0)))
                        .append(word.substring(1));
            }
        }
        return builder.toString();
    }

    public static String actor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            return "system";
        }
        return authentication.getName();
    }

    public static String joinNames(java.util.Collection<String> names) {
        return names.stream().filter(name -> name != null && !name.isBlank())
                .collect(Collectors.joining(", "));
    }
}
