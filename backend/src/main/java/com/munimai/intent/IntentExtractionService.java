package com.munimai.intent;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class IntentExtractionService {

    private final StructuredLlmAdapter structuredLlmAdapter;
    private final RuleBasedIntentExtractor ruleBasedIntentExtractor;

    /**
     * Produces one normalized intent and explicitly compares the structured model
     * output with the deterministic parser. Any disagreement becomes a confirmation
     * reason rather than being silently written to the ledger.
     */
    public ParsedIntent extract(String transcript) {
        ParsedIntent llm = structuredLlmAdapter.extract(transcript);
        ParsedIntent rules = ruleBasedIntentExtractor.extract(transcript);
        if (llm == null) {
            return rules;
        }

        LinkedHashSet<String> ambiguities = new LinkedHashSet<>();
        ambiguities.addAll(llm.ambiguities());
        ambiguities.addAll(rules.ambiguities());

        if (llm.amount() != null && rules.amount() != null
                && llm.amount().compareTo(rules.amount()) != 0) {
            ambiguities.add("Parser disagreement: model amount ₹" + llm.amount().stripTrailingZeros().toPlainString()
                    + " vs rules amount ₹" + rules.amount().stripTrailingZeros().toPlainString());
        }
        if (llm.direction() != null && rules.direction() != null && llm.direction() != rules.direction()) {
            ambiguities.add("Parser disagreement: model direction " + llm.direction()
                    + " vs rules direction " + rules.direction());
        }

        List<java.math.BigDecimal> candidates = new ArrayList<>(llm.amountCandidates());
        for (java.math.BigDecimal candidate : rules.amountCandidates()) {
            if (candidates.stream().noneMatch(existing -> existing.compareTo(candidate) == 0)) {
                candidates.add(candidate);
            }
        }

        return new ParsedIntent(
                llm.action(),
                llm.contactName() != null ? llm.contactName() : rules.contactName(),
                llm.amount() != null ? llm.amount() : rules.amount(),
                llm.direction() != null ? llm.direction() : rules.direction(),
                llm.category() != null ? llm.category() : rules.category(),
                llm.note() != null ? llm.note() : rules.note(),
                Math.min(llm.confidence(), rules.confidence()),
                List.copyOf(candidates),
                List.copyOf(ambiguities),
                llm.engine()
        );
    }
}
