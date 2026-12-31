package com.black.assistant;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.service.voice.VoiceInteractionService;
import android.service.voice.VoiceInteractionSession;
import android.service.voice.VoiceInteractionSessionService;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;

public class Assistant extends VoiceInteractionService {
    @Override
    public void onReady() {
        super.onReady();
        SharedPreferences p = getSharedPreferences("black", MODE_PRIVATE);
        int boot = Settings.Global.getInt(getContentResolver(),
                Settings.Global.BOOT_COUNT, 0);
        if (p.getInt("boot", -1) == boot || p.getString("key", "").isEmpty()
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) return;
        try {
            startForegroundService(new Intent(this, KeepService.class));
            p.edit().putInt("boot", boot).apply();
        } catch (Exception e) {
            android.util.Log.e("Black", "start", e);
        }
    }

    public static class Session extends VoiceInteractionSessionService {
        @Override
        public VoiceInteractionSession onNewSession(Bundle args) {
            return new VoiceInteractionSession(this);
        }
    }

    public static class Recognizer extends RecognitionService {
        @Override
        protected void onStartListening(Intent i, Callback c) {
            try {
                c.error(SpeechRecognizer.ERROR_CLIENT);
            } catch (android.os.RemoteException ignored) { }
        }
        @Override protected void onCancel(Callback c) { }
        @Override protected void onStopListening(Callback c) { }
    }
}
