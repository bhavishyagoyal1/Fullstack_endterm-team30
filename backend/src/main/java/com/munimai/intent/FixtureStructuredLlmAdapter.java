package com.munimai.intent;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Drop-in fixture for a hosted structured-output LLM. It deliberately returns the
 * same schema a real adapter would return, so swapping in an HTTP adapter does not
 * require any change to the ingestion pipeline.
 */
@Component
@RequiredArgsConstructor
public class FixtureStructuredLlmAdapter implements StructuredLlmAdapter {

    private final RuleBasedIntentExtractor ruleBasedIntentExtractor;

    @Override
    public ParsedIntent extract(String transcript) {
        ParsedIntent parsed = ruleBasedIntentExtractor.extract(transcript);
        return new ParsedIntent(
                parsed.action(),
                parsed.contactName(),
                parsed.amount(),
                parsed.direction(),
                parsed.category(),
                parsed.note(),
                parsed.confidence(),
                parsed.amountCandidates(),
                parsed.ambiguities(),
                "fixture-structured-llm"
        );
    }

    @Override
    public String provider() {
        return "fixture";
    }
}
