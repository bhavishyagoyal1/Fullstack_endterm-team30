package com.munimai.media;

public record TranscriptionResult(
        String text,
        String language,
        double confidence,
        String engine
) {
}
