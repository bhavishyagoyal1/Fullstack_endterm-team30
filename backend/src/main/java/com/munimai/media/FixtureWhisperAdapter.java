package com.munimai.media;

import com.munimai.common.BadRequestException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "munimai.ai.whisper", name = "provider", havingValue = "fixture", matchIfMissing = true)
public class FixtureWhisperAdapter implements WhisperAdapter {

    @Override
    public TranscriptionResult transcribe(AudioInput input) {
        if (input.fixtureTranscript() != null && !input.fixtureTranscript().isBlank()) {
            return new TranscriptionResult(
                    input.fixtureTranscript().trim(),
                    input.language() == null || input.language().isBlank() ? "hi" : input.language(),
                    0.93,
                    "fixture-whisper"
            );
        }
        throw new BadRequestException(
                "AUDIO_TRANSCRIPT_REQUIRED",
                "Fixture audio messages must include a 'transcript' field. Set munimai.ai.whisper.provider=http to use Whisper."
        );
    }

    @Override
    public String provider() {
        return "fixture";
    }
}
