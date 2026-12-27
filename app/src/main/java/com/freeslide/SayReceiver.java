package com.freeslide;

import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/** A message typed straight into the notification, without opening anything. */
public class SayReceiver extends BroadcastReceiver {

    public static final String KEY = "say_text";

    @Override
    public void onReceive(Context context, Intent intent) {
        Bundle b = RemoteInput.getResultsFromIntent(intent);
        if (b == null) return;
        CharSequence cs = b.getCharSequence(KEY);
        if (cs == null) return;
        String text = cs.toString().trim();
        if (text.isEmpty()) return;
        Runner.tell(text);
        Journal.said("You: " + text);
        Journal.line("from the notification: " + text);
    }
}
