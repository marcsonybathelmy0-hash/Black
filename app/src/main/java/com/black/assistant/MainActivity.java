package com.black.assistant;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.media.*;
import android.os.Bundle;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

public class MainActivity extends Activity {
    private static final String API = "https://generativelanguage.googleapis.com/v1beta/";
    private TextView screen;
    private SharedPreferences prefs;
    private volatile int run;
    private volatile boolean visible;
    private boolean greeted, asked, live;
    private AlertDialog dialog;
    private final ArrayList<String> history = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("black", MODE_PRIVATE);
        screen = new TextView(this);
        screen.setTextSize(22);
        screen.setGravity(Gravity.CENTER);
        screen.setPadding(40, 40, 40, 40);
        screen.setOnClickListener(v -> start());
        screen.setOnLongClickListener(v -> { run++; askKey(); return true; });
        setContentView(screen);
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        if (!live) start();
    }

    @Override protected void onPause() {
        visible = false;
        super.onPause();
    }

    @Override protected void onDestroy() {
        run++;
        super.onDestroy();
    }

    private void show(String s) { runOnUiThread(() -> screen.setText(s)); }

    private void askKey() {
        if (dialog != null && dialog.isShowing()) return;
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        dialog = new AlertDialog.Builder(this)
                .setTitle("Kole kle Gemini ou a")
                .setView(input)
                .setPositiveButton("OK", (d, w) -> {
                    prefs.edit().putString("key",
                            input.getText().toString().trim()).apply();
                    screen.post(this::start);
                }).show();
    }

    private void start() {
        if (prefs.getString("key", "").isEmpty()) { askKey(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            if (!asked) {
                asked = true;
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            } else show("Bay pèmisyon mikro a nan Paramètres.");
            return;
        }
        startForegroundService(new Intent(this, KeepService.class));
        live = true;
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        int id = ++run;
        new Thread(() -> loop(id)).start();
    }

    private void loop(int id) {
        while (id == run) {
            try {
                if (!greeted) {
                    speak("Bonjou, se Black. Kijan ou ye jodi a?", id);
                    greeted = true;
                }
                show("M ap koute w…");
                byte[] wav = record(id);
                if (wav == null) continue;
                show("M ap reflechi…");
                JSONObject o = think(wav);
                String reply = o.optString("repons").trim();
                if (id != run || reply.isEmpty()) continue;
                history.add("Itilizatè: " + o.optString("tande") + " | Black: " + reply);
                if (history.size() > 6) history.remove(0);
                if (reply.startsWith("OUVRI:")) openApp(reply.substring(6).trim(), id);
                else if (reply.startsWith("NOUVEL:")) speak(news(reply.substring(7).trim()), id);
                else if (reply.startsWith("MESAJ:")) message(reply.substring(6).trim(), id);
                else speak(reply, id);
            } catch (Exception e) {
                show(e.getMessage() + "\n\nM ap eseye ankò nan 1 minit.");
                for (int i = 0; i < 600 && id == run; i++)
                    android.os.SystemClock.sleep(100);
            }
        }
    }

    private byte[] record(int id) throws Exception {
        int rate = 16000;
        int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                Math.max(min, 6400));
        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        ArrayDeque<byte[]> before = new ArrayDeque<>();
        short[] buf = new short[1600];
        double noise = 80;
        boolean started = false;
        int quiet = 0;
        try {
            r.startRecording();
            while (id == run) {
                int n = r.read(buf, 0, buf.length);
                if (n <= 0) throw new Exception("Mikro a pa mache.");
                byte[] chunk = new byte[n * 2];
                double sum = 0;
                for (int i = 0; i < n; i++) {
                    chunk[i * 2] = (byte) buf[i];
                    chunk[i * 2 + 1] = (byte) (buf[i] >> 8);
                    sum += (double) buf[i] * buf[i];
                }
                double level = Math.sqrt(sum / n);
                double limit = Math.max(250, noise * 2);
                if (!started && level <= limit) {
                    noise = noise * 0.9 + level * 0.1;
                    before.add(chunk);
                    if (before.size() > 3) before.remove();
                    continue;
                }
                if (!started) {
                    started = true;
                    for (byte[] c : before) pcm.write(c);
                }
                pcm.write(chunk);
                quiet = level < limit ? quiet + 1 : 0;
                if (quiet >= 12 || pcm.size() > rate * 2 * 15) break;
            }
        } finally {
            r.release();
        }
        if (!started || id != run) return null;
        java.nio.ByteBuffer h = java.nio.ByteBuffer.allocate(44 + pcm.size())
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes()).putInt(36 + pcm.size()).put("WAVEfmt ".getBytes());
        h.putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate);
        h.putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        h.put("data".getBytes()).putInt(pcm.size()).put(pcm.toByteArray());
        return h.array();
    }

    private JSONObject obj(String k, Object v) throws JSONException {
        return new JSONObject().put(k, v);
    }

    private JSONArray arr(Object... v) {
        JSONArray a = new JSONArray();
        for (Object x : v) a.put(x);
        return a;
    }

    private JSONObject think(byte[] wav) throws Exception {
        String rules = "Ou se Black, yon asistan. Reponn an kreyòl ayisyen, "
                + "kout e natirèl. Si moun nan mande louvri yon aplikasyon, "
                + "repons = OUVRI:non aplikasyon an. Si li mande nouvèl, repons = "
                + "NOUVEL:sijè a an fransè (Haïti si li pa di). Si li mande ekri "
                + "oswa voye yon mesaj, repons = MESAJ:tèks mesaj la; si tèks la "
                + "manke, mande l. Si pa gen pawòl klè, repons vid. "
                + "Reponn an JSON: {\"tande\":\"...\",\"repons\":\"...\"}";
        JSONObject audio = obj("mime_type", "audio/wav")
                .put("data", Base64.encodeToString(wav, Base64.NO_WRAP));
        JSONObject body = obj("system_instruction",
                obj("parts", arr(obj("text", rules))))
                .put("contents", arr(obj("parts", arr(
                        obj("text", "Istwa: " + history),
                        obj("inline_data", audio)))))
                .put("generationConfig",
                        obj("response_mime_type", "application/json"));
        return new JSONObject(ask(body));
    }

    private String ask(JSONObject body) throws Exception {
        JSONArray parts = post("models/gemini-3.5-flash-lite:generateContent", body)
                .getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts");
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject p = parts.getJSONObject(i);
            if (!p.optBoolean("thought")) text.append(p.optString("text"));
        }
        return text.toString();
    }

    private String news(String topic) throws Exception {
        URL url = new URL("https://news.google.com/rss/search?q="
                + URLEncoder.encode(topic + " when:2d", "UTF-8")
                + "&hl=fr&gl=HT&ceid=HT:fr");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        StringBuilder xml = new StringBuilder();
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(c.getInputStream(), "UTF-8"))) {
            for (String line; (line = in.readLine()) != null; ) xml.append(line);
        }
        StringBuilder titles = new StringBuilder();
        Matcher m = Pattern.compile("<item><title>(.*?)</title>").matcher(xml);
        for (int i = 0; i < 5 && m.find(); i++) titles.append(m.group(1)).append('\n');
        if (titles.length() == 0) return "Mwen pa jwenn nouvèl sou sa.";
        return ask(obj("contents", arr(obj("parts", arr(obj("text",
                "Rezime tit sa yo an kreyòl ayisyen, 3 fraz kout. Di sous yo. "
                + "Pa ajoute anyen ki pa ladan yo:\n" + titles))))));
    }

    private void message(String text, int id) throws Exception {
        if (!visible) {
            speak("Louvri Black sou ekran an, epi mande m sa ankò.", id);
            return;
        }
        speak("Mwen prepare mesaj la. Chwazi moun nan, verifye, epi peze voye.", id);
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text);
        runOnUiThread(() -> startActivity(Intent.createChooser(send, "Voye mesaj")));
    }

    private void speak(String text, int id) throws Exception {
        show(text);
        JSONObject note = obj("type", "speech_metadata")
                .put("style", "clear, natural, warm");
        JSONObject content = obj("type", "text").put("text", text)
                .put("annotations", arr(note));
        JSONObject body = obj("model", "gemini-3.8-flash-lite-tts")
                .put("store", false)
                .put("input", arr(obj("type", "user_input")
                        .put("content", arr(content))))
                .put("response_format", obj("type", "audio"))
                .put("generation_config",
                        obj("speech_config", arr(obj("voice", "Iapetus"))));
        JSONArray steps = post("interactions", body).getJSONArray("steps");
        String data = null;
        for (int i = 0; i < steps.length(); i++) {
            JSONArray c = steps.getJSONObject(i).optJSONArray("content");
            for (int j = 0; c != null && j < c.length(); j++)
                if ("audio".equals(c.getJSONObject(j).optString("type")))
                    data = c.getJSONObject(j).getString("data");
        }
        if (data == null || id != run) return;
        File file = new File(getCacheDir(), "black.wav");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(Base64.decode(data, Base64.DEFAULT));
        }
        MediaPlayer player = new MediaPlayer();
        try {
            player.setDataSource(file.getPath());
            player.prepare();
            player.start();
            while (id == run && player.isPlaying()) Thread.sleep(100);
        } finally {
            player.release();
        }
    }

    private JSONObject post(String path, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(API + path).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("x-goog-api-key", prefs.getString("key", ""));
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.toString().getBytes("UTF-8"));
        }
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int n; in != null && (n = in.read(b)) > 0; ) bytes.write(b, 0, n);
        String text = bytes.toString("UTF-8");
        if (code == 429) throw new Exception("Ou rive nan limit gratis la.");
        if (code >= 400) throw new Exception("Erè " + code + ": " + text);
        return new JSONObject(text);
    }

    private void openApp(String name, int id) throws Exception {
        if (!visible) {
            speak("Louvri Black sou ekran an, epi mande m sa ankò.", id);
            return;
        }
        Intent main = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = getPackageManager();
        for (ResolveInfo app : pm.queryIntentActivities(main, 0)) {
            if (app.loadLabel(pm).toString().equalsIgnoreCase(name)) {
                speak("M ap louvri " + name, id);
                Intent go = pm.getLaunchIntentForPackage(app.activityInfo.packageName);
                runOnUiThread(() -> startActivity(go));
                return;
            }
        }
        speak("Mwen pa jwenn " + name, id);
    }
}
