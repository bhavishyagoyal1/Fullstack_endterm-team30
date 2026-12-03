package com.munimai.contact;

import com.munimai.common.BadRequestException;
import com.munimai.common.NotFoundException;
import com.munimai.common.TextNormalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContactService {

    private static final double MIN_MATCH_SCORE = 0.55;
    private static final double STRONG_MATCH_SCORE = 0.88;

    private final ContactRepository contactRepository;

    @Transactional(readOnly = true)
    public List<Contact> listActive() {
        return contactRepository.findByArchivedFalseOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public Contact findById(Long id) {
        return contactRepository.findById(id).orElseThrow(() -> new NotFoundException("Contact", id));
    }

    @Transactional(readOnly = true)
    public Contact findByNormalizedName(String normalizedName) {
        return contactRepository.findByNormalizedName(TextNormalizer.normalize(normalizedName)).orElse(null);
    }

    @Transactional
    public Contact create(String name, String phoneNumber, String notes) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isBlank()) {
            throw new BadRequestException("Contact name is required");
        }
        String normalized = TextNormalizer.normalize(trimmed);
        if (normalized.isBlank()) {
            throw new BadRequestException("Contact name must contain letters or numbers");
        }
        Contact existing = contactRepository.findByNormalizedName(normalized).orElse(null);
        if (existing != null) {
            return existing;
        }
        Contact contact = new Contact();
        contact.setName(TextNormalizer.titleCase(trimmed));
        contact.setNormalizedName(normalized);
        contact.setPhoneNumber(phoneNumber == null || phoneNumber.isBlank() ? null : phoneNumber.trim());
        contact.setNotes(notes == null || notes.isBlank() ? null : notes.trim());
        return contactRepository.save(contact);
    }

    @Transactional(readOnly = true)
    public ContactMatch resolve(String spokenName) {
        String normalized = TextNormalizer.normalize(spokenName);
        if (normalized.isBlank()) {
            return new ContactMatch(null, List.of(), false, "Contact name not detected");
        }

        Contact exact = contactRepository.findByNormalizedName(normalized).orElse(null);
        if (exact != null) {
            return new ContactMatch(exact, List.of(exact), false, "Exact contact match");
        }

        List<ScoredContact> scored = new ArrayList<>();
        for (Contact contact : contactRepository.findByArchivedFalseOrderByNameAsc()) {
            double score = similarity(normalized, contact.getNormalizedName());
            if (score >= MIN_MATCH_SCORE) {
                scored.add(new ScoredContact(contact, score));
            }
        }
        scored.sort(Comparator.comparingDouble(ScoredContact::score).reversed());

        if (scored.isEmpty()) {
            return new ContactMatch(null, List.of(), false, "No existing contact matched '" + spokenName + "'");
        }

        ScoredContact best = scored.get(0);
        List<Contact> candidates = scored.stream().map(ScoredContact::contact).limit(5).toList();
        if (scored.size() == 1 || best.score() >= STRONG_MATCH_SCORE
                && (scored.size() < 2 || best.score() - scored.get(1).score() >= 0.12)) {
            return new ContactMatch(best.contact(), candidates, false,
                    "Matched contact '" + best.contact().getName() + "'");
        }

        return new ContactMatch(null, candidates, true,
                "Multiple contacts matched '" + spokenName + "': "
                        + TextNormalizer.joinNames(candidates.stream().map(Contact::getName).toList()));
    }

    @Transactional
    public Contact findOrCreate(String name, String phoneNumber, String notes) {
        return create(name, phoneNumber, notes);
    }

    private double similarity(String left, String right) {
        if (left.equals(right)) {
            return 1.0;
        }
        if (right.contains(left) || left.contains(right)) {
            return 0.92;
        }

        String[] leftTokens = left.split(" ");
        String[] rightTokens = right.split(" ");
        int common = 0;
        for (String token : leftTokens) {
            for (String candidate : rightTokens) {
                if (token.equals(candidate)) {
                    common++;
                    break;
                }
            }
        }
        double tokenScore = (double) common / Math.max(leftTokens.length, rightTokens.length);

        int distance = levenshtein(left, right);
        double editScore = 1.0 - ((double) distance / Math.max(left.length(), right.length()));

        return Math.min(0.87, (tokenScore * 0.7) + (editScore * 0.3));
    }

    private int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int index = 0; index <= right.length(); index++) {
            previous[index] = index;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(
                        Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost
                );
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }

    private record ScoredContact(Contact contact, double score) {
    }

    public record ContactMatch(Contact contact, List<Contact> candidates, boolean ambiguous, String note) {
        public boolean matched() {
            return contact != null && !ambiguous;
        }
    }
}
