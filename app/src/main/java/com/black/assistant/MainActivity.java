package com.black.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.Gravity;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity implements RecognitionListener {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable listenTask = this::listen;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private TextView screen;
    private boolean active, speaking, ready;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        screen = new TextView(this);
        screen.setTextSize(24);
        screen.setGravity(Gravity.CENTER);
        screen.setText("Black");
        setContentView(screen);

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(this);

        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS) return;
            tts.setLanguage(Locale.FRANCE);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                public void onStart(String id) {}
                public void onDone(String id) { finished(); }
                public void onError(String id) { finished(); }
            });
            ready = true;
            say("Bonjour, c'est Black. Comment vas-tu ?");
        });

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }
    }

    private void finished() {
        handler.post(() -> {
            speaking = false;
            schedule(300);
        });
    }

    private void say(String text) {
        screen.setText(text);
        if (!ready) return;
        speaking = true;
        recognizer.cancel();
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "black");
    }

    private void schedule(long delay) {
        handler.removeCallbacks(listenTask);
        handler.postDelayed(listenTask, delay);
    }

    private void listen() {
        if (!active || speaking || checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) return;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR");
        recognizer.startListening(i);
    }

    private void answer(String heard) {
        String text = heard.toLowerCase(Locale.FRANCE).trim();
        if (text.startsWith("ouvre ")) {
            openApp(text.substring(6).trim());
        } else if (text.contains("bonjour") || text.contains("salut")) {
            say("Bonjour ! Que puis-je faire pour toi ?");
        } else {
            say("Tu as dit : " + heard);
        }
    }

    private void openApp(String name) {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo app : getPackageManager().queryIntentActivities(main, 0)) {
            String label = app.loadLabel(getPackageManager()).toString();
            if (label.equalsIgnoreCase(name)) {
                say("J'ouvre " + label);
                startActivity(getPackageManager()
                        .getLaunchIntentForPackage(app.activityInfo.packageName));
                return;
            }
        }
        say("Je ne trouve pas " + name);
    }

    @Override
    public void onResults(Bundle results) {
        ArrayList<String> list =
                results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (list != null && !list.isEmpty()) answer(list.get(0));
        else schedule(500);
    }

    @Override
    public void onError(int error) { schedule(1000); }

    @Override
    protected void onResume() {
        super.onResume();
        active = true;
        schedule(500);
    }

    @Override
    protected void onPause() {
        super.onPause();
        active = false;
        handler.removeCallbacks(listenTask);
        recognizer.cancel();
    }

    @Override
    protected void onDestroy() {
        recognizer.destroy();
        tts.shutdown();
        super.onDestroy();
    }

    public void onReadyForSpeech(Bundle b) {}
    public void onBeginningOfSpeech() {}
    public void onRmsChanged(float v) {}
    public void onBufferReceived(byte[] b) {}
    public void onEndOfSpeech() {}
    public void onPartialResults(Bundle b) {}
    public void onEvent(int t, Bundle b) {}
}
