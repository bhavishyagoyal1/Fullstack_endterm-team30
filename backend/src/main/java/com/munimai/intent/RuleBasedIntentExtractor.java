package com.munimai.intent;

import com.munimai.common.TextNormalizer;
import com.munimai.ledger.LedgerDirection;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class RuleBasedIntentExtractor {

    private static final Pattern AMOUNT_PATTERN = Pattern.compile(
            "(?iu)(?<![0-9])([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*"
                    + "(k|thousand|hazaar|hazar|lakh|lac|crore|सौ|हज़ार|हजार|लाख|करोड़)?(?![\\p{L}\\p{N}])"
    );

    private static final Pattern CONTACT_BEFORE_POSTPOSITION = Pattern.compile(
            "(?iu)([\\p{L}][\\p{L}\\p{M}.'-]*(?:\\s+[\\p{L}][\\p{L}\\p{M}.'-]*){0,3})\\s+"
                    + "(ko|se|ne|ka|ki|ke)\\b"
    );

    private static final Pattern CONTACT_BEFORE_AMOUNT = Pattern.compile(
            "(?iu)([\\p{L}][\\p{L}\\p{M}.'-]*(?:\\s+[\\p{L}][\\p{L}\\p{M}.'-]*){0,2})\\s+"
                    + "(?:₹|rs\\.?|inr|\\d)"
    );

    private static final Pattern CONTACT_WITH_POSTPOSITION = Pattern.compile(
            "(?iu)([\\p{L}][\\p{L}\\p{M}.'-]*(?:\\s+[\\p{L}][\\p{L}\\p{M}.'-]*){0,3})\\s+(ko|se|ne)\\b"
    );

    private static final Set<String> STOP_WORDS = Set.of(
            "aaj", "kal", "parso", "abhi", "ab", "main", "maine", "hum", "humne",
            "please", "pls", "kripya", "sir", "madam", "ji", "bhai", "ben",
            "ko", "se", "ne", "ka", "ki", "ke", "liye", "liya", "diya",
            "diye", "de", "di", "rs", "inr", "rupees", "rupaye", "rupya", "aur",
            "and", "to", "from", "for", "paid", "pay", "gave", "give", "received",
            "got", "spent", "the", "bill", "payment", "udhaar", "udhar"
    );

    private static final Set<String> CATEGORY_WORDS = Set.of(
            "diesel", "petrol", "fuel", "stock", "saman", "saaman", "maal", "inventory",
            "rent", "kiraya", "salary", "tankhwah", "bijli", "electricity", "chai", "tea",
            "khana", "food", "transport", "auto", "tempo", "gaadi", "loan", "bill",
            "payment", "udhaar", "udhar", "general", "खाना", "चाय", "डीजल", "पेट्रोल",
            "किराया", "सामान", "बिजली", "माल", "उधार", "बिल"
    );

    private static final Set<String> GAVE_WORDS = Set.of(
            "diya", "diye", "di", "de", "paid", "pay", "gave", "give", "spent",
            "kharch", "kharcha", "nikala", "sent", "transfer", "transferred",
            "दिया", "दिए", "दे", "खर्च", "भेजा"
    );

    private static final Set<String> TOOK_WORDS = Set.of(
            "liya", "liye", "li", "received", "receive", "got", "mila", "mile",
            "aaya", "aayi", "credited", "collected", "jama", "vasool",
            "लिया", "लिए", "मिला", "मिले", "आया", "जमा"
    );

    private static final Map<String, Integer> WORD_NUMBERS = Map.ofEntries(
            Map.entry("ek", 1), Map.entry("do", 2), Map.entry("teen", 3),
            Map.entry("char", 4), Map.entry("chaar", 4), Map.entry("panch", 5),
            Map.entry("paanch", 5), Map.entry("chhe", 6), Map.entry("che", 6),
            Map.entry("saat", 7), Map.entry("aath", 8), Map.entry("nau", 9),
            Map.entry("das", 10), Map.entry("bees", 20), Map.entry("pachas", 50),
            Map.entry("pachaas", 50), Map.entry("sau", 100), Map.entry("hazaar", 1000),
            Map.entry("hazar", 1000), Map.entry("thousand", 1000), Map.entry("lakh", 100000),
            Map.entry("lac", 100000), Map.entry("crore", 10000000),
            Map.entry("एक", 1), Map.entry("दो", 2), Map.entry("तीन", 3),
            Map.entry("चार", 4), Map.entry("पांच", 5), Map.entry("पाँच", 5),
            Map.entry("छह", 6), Map.entry("सात", 7), Map.entry("आठ", 8),
            Map.entry("नौ", 9), Map.entry("दस", 10), Map.entry("बीस", 20),
            Map.entry("पचास", 50), Map.entry("सौ", 100), Map.entry("हज़ार", 1000),
            Map.entry("हजार", 1000), Map.entry("लाख", 100000), Map.entry("करोड़", 10000000)
    );

    private static final Set<String> SCALE_WORDS = Set.of(
            "sau", "hazaar", "hazar", "thousand", "lakh", "lac", "crore",
            "सौ", "हज़ार", "हजार", "लाख", "करोड़"
    );

    private static final Map<String, String> CATEGORIES = Map.ofEntries(
            Map.entry("diesel", "fuel"), Map.entry("petrol", "fuel"), Map.entry("fuel", "fuel"),
            Map.entry("डीजल", "fuel"), Map.entry("पेट्रोल", "fuel"),
            Map.entry("stock", "stock"), Map.entry("saman", "stock"), Map.entry("saaman", "stock"),
            Map.entry("maal", "stock"), Map.entry("inventory", "stock"),
            Map.entry("सामान", "stock"), Map.entry("माल", "stock"),
            Map.entry("rent", "rent"), Map.entry("kiraya", "rent"), Map.entry("किराया", "rent"),
            Map.entry("salary", "salary"), Map.entry("tankhwah", "salary"),
            Map.entry("bijli", "utilities"), Map.entry("electricity", "utilities"),
            Map.entry("बिजली", "utilities"),
            Map.entry("chai", "food"), Map.entry("tea", "food"), Map.entry("khana", "food"),
            Map.entry("food", "food"), Map.entry("चाय", "food"), Map.entry("खाना", "food"),
            Map.entry("transport", "transport"), Map.entry("auto", "transport"),
            Map.entry("tempo", "transport"), Map.entry("gaadi", "transport"),
            Map.entry("loan", "loan"), Map.entry("udhaar", "loan"), Map.entry("udhar", "loan"),
            Map.entry("उधार", "loan"),
            Map.entry("bill", "bills"), Map.entry("बिल", "bills"),
            Map.entry("payment", "payment")
    );

    private static final String[] DEBIT_MARKERS = {
            "diya", "diye", "di", "de", "paid", "pay", "gave", "give", "spent",
            "kharch", "kharcha", "nikala", "sent", "transfer", "transferred",
            "दिया", "दिए", "दे", "खर्च", "भेजा"
    };

    private static final String[] CREDIT_MARKERS = {
            "liya", "liye", "li", "received", "receive", "got", "mila", "mile",
            "aaya", "aayi", "credited", "collected", "jama", "vasool",
            "लिया", "लिए", "मिला", "मिले", "आया", "जमा"
    };

    public ParsedIntent extract(String rawText) {
        String text = TextNormalizer.asciiDigits(rawText == null ? "" : rawText).trim();
        String lower = text.toLowerCase(Locale.ROOT);

        boolean query = isBalanceQuery(lower);
        List<AmountMatch> matches = findAmounts(text, lower);
        List<BigDecimal> candidates = distinctValues(matches);
        BigDecimal amount = primaryAmount(matches, lower);
        DirectionResult directionResult = findDirection(lower);
        String contactName = findContactName(text);

        List<String> ambiguities = new ArrayList<>();
        if (query) {
            if (contactName == null) {
                ambiguities.add("Contact name not detected for balance query");
            }
        } else {
            if (amount == null) {
                ambiguities.add("Amount not detected");
            }
            if (directionResult.direction() == null) {
                ambiguities.add(directionResult.note());
            }
            if (contactName == null) {
                ambiguities.add("Contact name not detected");
            }
            if (candidates.size() > 1) {
                ambiguities.add("Multiple amounts detected: " + formatAmounts(candidates)
                        + ". Confirm which amount should be posted.");
            }
        }

        String category = findCategory(lower);
        IntentAction action = query ? IntentAction.QUERY_BALANCE : IntentAction.RECORD_ENTRY;
        double confidence = 0.97;
        confidence -= ambiguities.size() * 0.14;
        if (contactName == null) {
            confidence -= 0.10;
        }
        if (amount == null && !query) {
            confidence -= 0.10;
        }
        confidence = Math.max(0.25, Math.min(0.99, confidence));

        String note = text.length() > 900 ? text.substring(0, 900) : text;

        return new ParsedIntent(
                action,
                contactName,
                amount,
                directionResult.direction(),
                category,
                note,
                confidence,
                candidates,
                List.copyOf(ambiguities),
                "rules-v1"
        );
    }

    private List<AmountMatch> findAmounts(String text, String lower) {
        List<AmountMatch> matches = new ArrayList<>();
        Matcher matcher = AMOUNT_PATTERN.matcher(text);
        while (matcher.find()) {
            String numeric = matcher.group(1).replace(",", "");
            BigDecimal value = new BigDecimal(numeric);
            String suffix = matcher.group(2) == null ? "" : matcher.group(2).toLowerCase(Locale.ROOT);
            if (suffix.equals("k")) {
                value = value.multiply(BigDecimal.valueOf(1000));
            } else if (suffix.equals("thousand") || suffix.equals("hazaar") || suffix.equals("hazar")
                    || suffix.equals("हज़ार") || suffix.equals("हजार")) {
                value = value.multiply(BigDecimal.valueOf(1000));
            } else if (suffix.equals("lakh") || suffix.equals("lac") || suffix.equals("लाख")) {
                value = value.multiply(BigDecimal.valueOf(100000));
            } else if (suffix.equals("crore") || suffix.equals("करोड़")) {
                value = value.multiply(BigDecimal.valueOf(10000000));
            }
            value = value.setScale(2, RoundingMode.HALF_UP);
            if (value.signum() > 0 && value.compareTo(BigDecimal.valueOf(100_000_000)) <= 0) {
                matches.add(new AmountMatch(value, matcher.start(1), matcher.end(1)));
            }
        }

        if (matches.isEmpty()) {
            matches.addAll(findWordAmounts(lower));
        }
        return matches;
    }

    private List<AmountMatch> findWordAmounts(String lower) {
        List<AmountMatch> results = new ArrayList<>();
        String[] tokens = lower.split("\\s+");
        int index = 0;
        while (index < tokens.length) {
            String token = tokens[index];
            if (!WORD_NUMBERS.containsKey(token)) {
                index++;
                continue;
            }
            int end = index;
            boolean hasScale = false;
            long total = 0;
            long current = 0;
            while (end < tokens.length && WORD_NUMBERS.containsKey(tokens[end])) {
                int value = WORD_NUMBERS.get(tokens[end]);
                if (SCALE_WORDS.contains(tokens[end])) {
                    hasScale = true;
                }
                if (value == 100) {
                    current = (current == 0 ? 1 : current) * 100;
                } else if (value >= 1000) {
                    current = (current == 0 ? 1 : current) * value;
                    total += current;
                    current = 0;
                } else {
                    current += value;
                }
                end++;
            }
            if (current > 0) {
                total += current;
            }
            if (hasScale && total > 0) {
                int startIndex = lower.indexOf(tokens[index]);
                results.add(new AmountMatch(BigDecimal.valueOf(total).setScale(2, RoundingMode.HALF_UP),
                        Math.max(0, startIndex), Math.max(0, startIndex)));
            }
            index = Math.max(end, index + 1);
        }
        return results;
    }

    private BigDecimal primaryAmount(List<AmountMatch> matches, String lower) {
        if (matches.isEmpty()) {
            return null;
        }
        if (matches.size() == 1) {
            return matches.get(0).value();
        }
        int markerIndex = firstMarkerIndex(lower);
        if (markerIndex < 0) {
            return matches.get(0).value();
        }
        AmountMatch best = matches.get(0);
        int bestDistance = Integer.MAX_VALUE;
        for (AmountMatch match : matches) {
            int distance = Math.abs(match.start() - markerIndex);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = match;
            }
        }
        return best.value();
    }

    private List<BigDecimal> distinctValues(List<AmountMatch> matches) {
        LinkedHashSet<BigDecimal> values = new LinkedHashSet<>();
        for (AmountMatch match : matches) {
            values.add(match.value().stripTrailingZeros());
        }
        return values.stream().map(value -> value.setScale(2, RoundingMode.HALF_UP)).toList();
    }

    private DirectionResult findDirection(String lower) {
        boolean debit = containsAnyWord(lower, DEBIT_MARKERS);
        boolean credit = containsAnyWord(lower, CREDIT_MARKERS);

        Matcher matcher = CONTACT_WITH_POSTPOSITION.matcher(lower);
        if (matcher.find()) {
            String postposition = matcher.group(2);
            if ("ne".equals(postposition) && containsAnyWord(lower, "diya", "diye", "di", "paid", "gave", "दिया", "दिए")) {
                return new DirectionResult(LedgerDirection.CREDIT, "Contact gave money to shop");
            }
            if ("ne".equals(postposition) && containsAnyWord(lower, "liya", "liye", "li", "received", "got", "लिया", "लिए")) {
                return new DirectionResult(LedgerDirection.DEBIT, "Contact took money from shop");
            }
            if ("ko".equals(postposition) && debit) {
                return new DirectionResult(LedgerDirection.DEBIT, "Money given to contact");
            }
            if ("se".equals(postposition) && credit) {
                return new DirectionResult(LedgerDirection.CREDIT, "Money received from contact");
            }
        }

        if (debit && credit) {
            return new DirectionResult(null, "Direction is ambiguous: both 'diya' and 'liya' appear");
        }
        if (debit) {
            return new DirectionResult(LedgerDirection.DEBIT, "Money given out");
        }
        if (credit) {
            return new DirectionResult(LedgerDirection.CREDIT, "Money received");
        }
        return new DirectionResult(null, "Direction not clear (use diya/liya, paid/received)");
    }

    private String findContactName(String text) {
        Matcher matcher = CONTACT_BEFORE_POSTPOSITION.matcher(text);
        while (matcher.find()) {
            String candidate = cleanName(matcher.group(1));
            if (candidate != null) {
                return candidate;
            }
        }

        matcher = CONTACT_BEFORE_AMOUNT.matcher(text);
        while (matcher.find()) {
            String candidate = cleanName(matcher.group(1));
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }

    private String cleanName(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.replaceAll("[^\\p{L}\\p{M}\\s.'-]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (cleaned.isBlank()) {
            return null;
        }

        List<String> tokens = new ArrayList<>(List.of(cleaned.split("\\s+")));
        while (!tokens.isEmpty() && STOP_WORDS.contains(tokens.get(0).toLowerCase(Locale.ROOT))) {
            tokens.remove(0);
        }
        while (!tokens.isEmpty() && STOP_WORDS.contains(tokens.get(tokens.size() - 1).toLowerCase(Locale.ROOT))) {
            tokens.remove(tokens.size() - 1);
        }
        if (tokens.isEmpty() || tokens.size() > 3) {
            return null;
        }
        boolean onlyCategory = tokens.stream()
                .allMatch(token -> CATEGORY_WORDS.contains(token.toLowerCase(Locale.ROOT)));
        if (onlyCategory) {
            return null;
        }
        return String.join(" ", tokens);
    }

    private String findCategory(String lower) {
        for (Map.Entry<String, String> entry : CATEGORIES.entrySet()) {
            if (containsWord(lower, entry.getKey())) {
                return entry.getValue();
            }
        }
        return "general";
    }

    private boolean isBalanceQuery(String lower) {
        return containsAny(lower, "kitna", "kitne", "balance", "baki", "baaki",
                "how much", "hisab", "hisaab", "बकाया", "कितना", "हिसाब");
    }

    private int firstMarkerIndex(String lower) {
        int best = -1;
        for (String marker : concat(DEBIT_MARKERS, CREDIT_MARKERS)) {
            Matcher matcher = Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])" + Pattern.quote(marker)
                    + "(?![\\p{L}\\p{N}])").matcher(lower);
            if (matcher.find()) {
                int index = matcher.start();
                if (best < 0 || index < best) {
                    best = index;
                }
            }
        }
        return best;
    }

    private boolean containsAnyWord(String value, String... needles) {
        for (String needle : needles) {
            if (containsWord(value, needle)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsAny(String value, String... needles) {
        for (String needle : needles) {
            if (value.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsWord(String value, String word) {
        return Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])" + Pattern.quote(word)
                + "(?![\\p{L}\\p{N}])").matcher(value).find();
    }

    private String[] concat(String[] first, String[] second) {
        String[] result = new String[first.length + second.length];
        System.arraycopy(first, 0, result, 0, first.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    private String formatAmounts(List<BigDecimal> amounts) {
        return amounts.stream().map(amount -> "₹" + amount.stripTrailingZeros().toPlainString())
                .reduce((left, right) -> left + ", " + right).orElse("");
    }

    private record AmountMatch(BigDecimal value, int start, int end) {
    }

    private record DirectionResult(LedgerDirection direction, String note) {
    }
}
