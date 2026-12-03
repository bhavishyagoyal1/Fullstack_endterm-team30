package com.munimai.intent;

public interface StructuredLlmAdapter {

    ParsedIntent extract(String transcript);

    String provider();
}
