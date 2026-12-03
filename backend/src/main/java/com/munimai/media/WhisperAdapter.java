package com.munimai.media;

public interface WhisperAdapter {

    TranscriptionResult transcribe(AudioInput input);

    String provider();
}
