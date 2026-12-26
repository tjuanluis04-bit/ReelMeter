package com.reelmeter;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.time.LocalDate;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView web;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF17122B);
        getWindow().setNavigationBarColor(0xFF17122B);
        web = new WebView(this);
        web.setBackgroundColor(0xFF17122B);
        web.getSettings().setJavaScriptEnabled(true);
        web.addJavascriptInterface(this, "App");
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
    }

    @Override protected void onResume() {
        super.onResume();
        web.evaluateJavascript("window.render && render()", null);
    }

    @JavascriptInterface public String data() throws JSONException {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return new JSONObject()
                .put("on", enabled != null && enabled.contains(getPackageName() + "/"))
                .put("bubble", getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("bubble", true))
                .put("log", String.join("\n", ReelService.LOG))
                .put("days", Db.get(this).week()).toString();
    }

    @JavascriptInterface public void bubble(boolean on) {
        getSharedPreferences("cfg", MODE_PRIVATE).edit().putBoolean("bubble", on).apply();
    }

    @JavascriptInterface public void share(String text) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, "Compartir registro"));
    }

    @JavascriptInterface public void enable() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }
}
