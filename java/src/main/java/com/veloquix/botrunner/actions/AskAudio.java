package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.internal.WellKnown;

/** A question asked by playing audio you supply: raw 16-bit, 8 kHz, mono PCM. */
@JsonTypeName("Ask")
public final class AskAudio extends Question<AskAudio> {
    @JsonProperty("output")
    private final AudioOutput output;

    /** Creates the question from its name and the audio that asks it. */
    public AskAudio(String name, byte[] audio) {
        super(name);
        this.output = new AudioOutput(audio);
    }

    /** Returns the audio that asks the question. */
    public byte[] audio() {
        return output.audio;
    }

    /** Returns how many extra times the audio is played after the first. */
    public int repeatCount() {
        return output.repeatCount;
    }

    /** Sets how many extra times the audio is played after the first. */
    public AskAudio repeatCount(int value) {
        output.repeatCount = value;
        return this;
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonTypeName("AudioOutput")
    private static final class AudioOutput {
        @JsonProperty("base64")
        private final byte[] audio;

        @JsonProperty("format")
        private final String format = WellKnown.AUDIO_FORMAT;

        @JsonProperty("repeatCount")
        private int repeatCount;

        AudioOutput(byte[] audio) {
            this.audio = audio;
        }
    }
}
