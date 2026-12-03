package com.munimai.ledger;

public enum LedgerDirection {
    DEBIT,
    CREDIT;

    public LedgerDirection opposite() {
        return this == DEBIT ? CREDIT : DEBIT;
    }
}
