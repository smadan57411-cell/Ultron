package com.ultron.ai;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import android.speech.tts.TextToSpeech;
import java.util.Locale;

public class MainActivity extends Activity {
    TextToSpeech speaker;
    TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(28, 30, 28, 30);
        root.setBackgroundColor(Color.rgb(10, 12, 20));

        TextView logo = new TextView(this);
        logo.setText("U L T R O N");
        logo.setTextSize(34);
        logo.setTextColor(Color.rgb(0, 220, 255));
        logo.setGravity(Gravity.CENTER);

        TextView subtitle = new TextView(this);
        subtitle.setText("PERSONAL AI ASSISTANT");
        subtitle.setTextColor(Color.LTGRAY);
        subtitle.setTextSize(13);
        subtitle.setGravity(Gravity.CENTER);

        status = new TextView(this);
        status.setText("\nSYSTEM ONLINE\n\nNamaste! Main ULTRON hoon.\nAapka personal AI assistant.");
        status.setTextColor(Color.WHITE);
        status.setTextSize(18);
        status.setGravity(Gravity.CENTER);
        status.setPadding(10, 45, 10, 45);

        Button voice = new Button(this);
        voice.setText("TEST HINDI VOICE");

        Button chat = new Button(this);
        chat.setText("AI CHAT - COMING SOON");

        root.addView(logo);
        root.addView(subtitle);
        root.addView(status);
        root.addView(voice);
        root.addView(chat);
        setContentView(root);

        speaker = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                speaker.setLanguage(new Locale("hi", "IN"));
            }
        });

        voice.setOnClickListener(v -> {
            if (speaker != null) {
                speaker.speak("नमस्ते, मैं अल्ट्रॉन हूँ। आपका स्वागत है।",
                    TextToSpeech.QUEUE_FLUSH, null, "ultron_greeting");
            }
        });

        chat.setOnClickListener(v ->
            Toast.makeText(this, "AI connection next step mein add hoga.",
                Toast.LENGTH_SHORT).show()
        );
    }

    @Override
    protected void onDestroy() {
        if (speaker != null) {
            speaker.stop();
            speaker.shutdown();
        }
        super.onDestroy();
    }
}
