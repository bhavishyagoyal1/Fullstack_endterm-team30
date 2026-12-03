package com.munimai.intent;

import com.munimai.ledger.LedgerDirection;
import java.math.BigDecimal;
import java.util.List;

public record ParsedIntent(
        IntentAction action,
        String contactName,
        BigDecimal amount,
        LedgerDirection direction,
        String category,
        String note,
        double confidence,
        List<BigDecimal> amountCandidates,
        List<String> ambiguities,
        String engine
) {
    public boolean requiresConfirmation() {
        return !ambiguities.isEmpty();
    }
}
