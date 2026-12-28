package com.freeslide;

/**
 * One message in a conversation with the model. Deliberately plain: no Android types, so the logic
 * that decides what the model sees can be compiled and tested on its own.
 */
public final class Msg {

    /** A voice message to send with this turn, as WAV bytes. */
    public byte[] audio;

    public final String role;
    public final String text;
    public final byte[] image;

    public Msg(String role, String text, byte[] image) {
        this.role = role;
        this.text = text;
        this.image = image;
    }
}
