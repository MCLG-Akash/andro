package com.example.jarvis;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int SPEECH = 1;
    private TextView status;
    private TextToSpeech voice;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setFitsSystemWindows(true);

        status = new TextView(this);
        status.setTextSize(20);
        status.setGravity(Gravity.CENTER);
        status.setPadding(40, 40, 40, 40);
        status.setText("Tap Talk and say:\nopen camera\nopen WhatsApp\nlock screen\ntorch on / torch off");

        Button talk = new Button(this);
        talk.setText("Talk");
        talk.setTextSize(28);
        talk.setOnClickListener(v -> listen());

        EditText box = new EditText(this);
        box.setHint("Or type a command");
        box.setSingleLine(true);

        Button run = new Button(this);
        run.setText("Run");
        run.setOnClickListener(v -> handle(box.getText().toString()));

        page.addView(status);
        page.addView(talk);
        page.addView(box);
        page.addView(run);
        setContentView(page);

        voice = new TextToSpeech(this, result -> { });
    }

    private void listen() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a command");
        try {
            startActivityForResult(i, SPEECH);
        } catch (Exception e) {
            say("Voice input is not available. Please type the command.");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == SPEECH && result == RESULT_OK && data != null) {
            ArrayList<String> words = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (words != null && !words.isEmpty()) handle(words.get(0));
        }
    }

    private void handle(String heard) {
        String c = heard.toLowerCase(Locale.ROOT).trim();
        if (c.matches(".*\\block\\b.*")) {
            lockScreen();
        } else if (c.contains("torch") || c.contains("flashlight")) {
            torch(!c.matches(".*\\boff\\b.*"));
        } else if (c.contains("open ")) {
            String name = c.substring(c.indexOf("open ") + 5)
                    .replaceFirst("^(the|tha|my) ", "")
                    .replaceFirst(" app$", "")
                    .trim();
            if (name.equals("camera")) openCamera();
            else openApp(name);
        } else {
            say("I don't know this command: " + heard);
        }
    }

    private void openCamera() {
        try {
            startActivity(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
            say("Opening camera");
        } catch (Exception e) {
            say("I could not open the camera");
        }
    }

    private void openApp(String name) {
        String wanted = name.replace(" ", "");
        if (wanted.isEmpty()) {
            say("Which app?");
            return;
        }
        PackageManager pm = getPackageManager();
        Intent all = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(all, 0);
        String found = null;
        for (ResolveInfo app : apps) {
            String label = app.loadLabel(pm).toString().toLowerCase(Locale.ROOT).replace(" ", "");
            if (label.equals(wanted)) {
                found = app.activityInfo.packageName;
                break;
            }
            if (found == null && label.contains(wanted)) found = app.activityInfo.packageName;
        }
        Intent launch = found == null ? null : pm.getLaunchIntentForPackage(found);
        if (launch == null) {
            say("I could not find " + name);
        } else {
            say("Opening " + name);
            startActivity(launch);
        }
    }

    private void lockScreen() {
        DevicePolicyManager manager = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        ComponentName admin = new ComponentName(this, LockReceiver.class);
        if (manager.isAdminActive(admin)) {
            manager.lockNow();
        } else {
            Intent ask = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            ask.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
            ask.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Allows My Jarvis to lock the screen.");
            startActivity(ask);
        }
    }

    private void torch(boolean on) {
        try {
            CameraManager cameras = (CameraManager) getSystemService(CAMERA_SERVICE);
            for (String id : cameras.getCameraIdList()) {
                Boolean flash = cameras.getCameraCharacteristics(id)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) {
                    cameras.setTorchMode(id, on);
                    say(on ? "Torch on" : "Torch off");
                    return;
                }
            }
            say("No torch found");
        } catch (Exception e) {
            say("I could not change the torch");
        }
    }

    private void say(String text) {
        status.setText(text);
        voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
    }

    @Override
    protected void onDestroy() {
        voice.shutdown();
        super.onDestroy();
    }
}
