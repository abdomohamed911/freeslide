package com.freeslide;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import java.io.ByteArrayOutputStream;

/** Records a short voice message in the app itself, as a WAV the model can read. */
public final class Voice {

    private static final int RATE = 16000;
    private static final int MAX_MS = 60000;

    private static AudioRecord rec;
    private static Thread pump;
    private static ByteArrayOutputStream pcm;
    private static volatile boolean on = false;
    private static long startedAt = 0;

    public static boolean recording() {
        return on;
    }

    public static boolean start() {
        if (on) return true;
        try {
            int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) min = 4096;
            rec = new AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min * 2, 8192));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
                rec.release();
                rec = null;
                return false;
            }
            pcm = new ByteArrayOutputStream();
            startedAt = System.currentTimeMillis();
            rec.startRecording();
            on = true;
            pump = new Thread(() -> {
                byte[] buf = new byte[4096];
                while (on) {
                    int n = rec.read(buf, 0, buf.length);
                    if (n > 0) pcm.write(buf, 0, n);
                    if (System.currentTimeMillis() - startedAt > MAX_MS) break;
                }
            }, "voice");
            pump.start();
            return true;
        } catch (Throwable t) {
            Journal.line("could not start the microphone: " + t.getClass().getSimpleName());
            stopQuietly();
            return false;
        }
    }

    /** Stops and returns a WAV, or null when nothing usable was recorded. */
    public static byte[] stop() {
        if (!on) return null;
        on = false;
        try {
            if (pump != null) {
                pump.join(2000);
                if (pump.isAlive()) {
                    // The tail is worth more than the wait, but a pump that never finishes must not
                    // hold the stop for ever. Say it, rather than losing the end silently.
                    Journal.line("voice: the recorder was still running when the stop was asked for");
                }
            }
        } catch (Throwable ignored) {
        }
        stopQuietly();
        byte[] raw = pcm == null ? new byte[0] : pcm.toByteArray();
        pcm = null;
        if (raw.length < RATE / 4) return null;
        return wav(raw);
    }

    public static int seconds() {
        return (int) Math.max(0, (System.currentTimeMillis() - startedAt) / 1000);
    }

    private static void stopQuietly() {
        try {
            if (rec != null) {
                rec.stop();
                rec.release();
            }
        } catch (Throwable ignored) {
        }
        rec = null;
    }

    private static byte[] wav(byte[] pcm) {
        int dataLen = pcm.length;
        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataLen);
        write(out, "RIFF");
        writeInt(out, 36 + dataLen);
        write(out, "WAVEfmt ");
        writeInt(out, 16);
        writeShort(out, 1);
        writeShort(out, 1);
        writeInt(out, RATE);
        writeInt(out, RATE * 2);
        writeShort(out, 2);
        writeShort(out, 16);
        write(out, "data");
        writeInt(out, dataLen);
        out.write(pcm, 0, dataLen);
        return out.toByteArray();
    }

    private static void write(ByteArrayOutputStream o, String s) {
        for (int i = 0; i < s.length(); i++) o.write(s.charAt(i));
    }

    private static void writeInt(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
        o.write((v >> 16) & 0xFF);
        o.write((v >> 24) & 0xFF);
    }

    private static void writeShort(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
    }
}
