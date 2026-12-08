package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.WellKnown;

/** Plays audio on a call: raw 16-bit, 8 kHz, mono PCM. */
@JsonTypeName("PlayAudio")
public final class PlayAudio extends ConnectionAction<PlayAudio> {
    @JsonProperty("audioAsBase64")
    private final byte[] audio;

    @JsonProperty("format")
    private final String format = WellKnown.AUDIO_FORMAT;

    @JsonProperty("repeatCount")
    private int repeatCount;

    @JsonProperty("channelType")
    private ChannelType channel = ChannelType.PHONE;

    /** Creates the play audio from its name and audio. */
    public PlayAudio(String name, byte[] audio) {
        super(name);
        this.audio = audio;
    }

    /** Returns the audio to play. */
    public byte[] audio() {
        return audio;
    }

    /** Returns how many extra times to play it after the first. */
    public int repeatCount() {
        return repeatCount;
    }

    /** Sets how many extra times to play it after the first. */
    public PlayAudio repeatCount(int value) {
        this.repeatCount = value;
        return this;
    }

    /** Returns the channel to play on. */
    public ChannelType channel() {
        return channel;
    }

    /** Sets the channel to play on. */
    public PlayAudio channel(ChannelType value) {
        this.channel = value;
        return this;
    }
}
