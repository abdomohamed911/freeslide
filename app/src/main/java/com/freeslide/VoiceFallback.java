package com.freeslide;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Voice when the live model cannot be used: still pictures instead of a live stream.
 *
 * A live session needs a model that speaks the live protocol. When the model in hand does not, the app
 * used to end the call and tell him to try again, which is not a fallback. This is the fallback: the
 * phone's own speech recognition hears one sentence, the sentence goes to the ordinary task loop, and the
 * loop sends still pictures of the screen the way it already does when a picture is needed. The answer is
 * spoken with the phone's own speech engine.
 *
 * It is deliberately small and it says what it is, on screen and in the journal, because a mode that
 * looks like the live one but is not would be worse than no voice at all. Every call is wrapped: a phone
 * with no speech recogniser says so instead of failing silently.
 */
public final class VoiceFallback {

    private static volatile boolean active = false;
    private static volatile String problem = "";
    private static SpeechRecognizer rec;
    private static TextToSpeech tts;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Once STARTING = new Once();

    public static boolean active() {
        return active;
    }

    public static String lastProblem() {
        return problem == null ? "" : problem;
    }

    /** True when this phone can hear and speak at all. */
    public static boolean possible(Context ctx) {
        try {
            return ctx != null && SpeechRecognizer.isRecognitionAvailable(ctx);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean start(final Context ctx) {
        if (active) return true;
        if (ctx == null) return false;
        if (!STARTING.begin()) return true;
        try {
            if (!possible(ctx)) {
                problem = "This phone has no speech recognition, so voice cannot fall back to still pictures.";
                Journal.line("voice fallback: no speech recogniser on this phone");
                return false;
            }
            active = true;
            problem = "";
            Journal.line("voice fallback: still pictures instead of a live session, because the live model "
                    + "did not accept the session");
            Overlay.showStatus(ctx, "voice: still pictures");
            Overlay.showLine(ctx, "This model has no live support, so voice is using still pictures: say a "
                    + "task and it runs as a normal task, and the answer is spoken.");
            try {
                tts = new TextToSpeech(ctx.getApplicationContext(), status -> {
                    if (status != TextToSpeech.SUCCESS) {
                        Journal.line("voice fallback: the speech engine did not start, answers will be silent");
                        return;
                    }
                    try {
                        tts.setLanguage(Locale.getDefault());
                    } catch (Throwable ignored) {
                    }
                });
            } catch (Throwable t) {
                Journal.line("voice fallback: the speech engine failed with " + Crash.firstLine(t));
            }
            listen(ctx);
            return true;
        } finally {
            STARTING.end();
        }
    }

    public static void stop() {
        active = false;
        try {
            if (rec != null) {
                rec.cancel();
                rec.destroy();
            }
        } catch (Throwable ignored) {
        }
        rec = null;
        try {
            if (tts != null) {
                tts.stop();
                tts.shutdown();
            }
        } catch (Throwable ignored) {
        }
        tts = null;
        Journal.line("voice fallback: stopped");
    }

    /** One sentence in, one task out. */
    private static void listen(final Context ctx) {
        if (!active) return;
        MAIN.post(() -> {
            try {
                if (rec == null) rec = SpeechRecognizer.createSpeechRecognizer(ctx.getApplicationContext());
                rec.setRecognitionListener(new RecognitionListener() {
                    @Override
                    public void onResults(Bundle results) {
                        String text = first(results);
                        if (text.isEmpty()) {
                            listen(ctx);
                            return;
                        }
                        Journal.line("voice fallback heard: " + text);
                        if (Runner.running) {
                            // A task is already going: this is a correction, and the same rule applies as
                            // for a typed one. The old plan is dropped, the new sentence is taken.
                            Runner.tell(text);
                            speak("Right, I will do that instead.");
                        } else {
                            SessionService.start(ctx, text);
                            speak("Working on it.");
                        }
                        // Listen again only after the run has had its turn, so two tasks never overlap.
                        MAIN.postDelayed(() -> listen(ctx), 3000);
                    }

                    @Override
                    public void onError(int error) {
                        Journal.line("voice fallback: the recogniser said " + error + ", listening again");
                        MAIN.postDelayed(() -> listen(ctx), 1500);
                    }

                    @Override public void onReadyForSpeech(Bundle p) { }
                    @Override public void onBeginningOfSpeech() { }
                    @Override public void onRmsChanged(float v) { }
                    @Override public void onBufferReceived(byte[] b) { }
                    @Override public void onEndOfSpeech() { }
                    @Override public void onPartialResults(Bundle b) { }
                    @Override public void onEvent(int type, Bundle b) { }
                });
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                rec.startListening(i);
            } catch (Throwable t) {
                problem = "The microphone could not be used: " + Crash.firstLine(t);
                Journal.line("voice fallback: " + problem);
            }
        });
    }

    private static String first(Bundle results) {
        try {
            ArrayList<String> said = results == null ? null
                    : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (said == null || said.isEmpty()) return "";
            String s = said.get(0);
            return s == null ? "" : s.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private static void speak(String text) {
        try {
            if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "freeslide");
        } catch (Throwable ignored) {
        }
    }
}
