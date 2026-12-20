package com.dahua.tvhome;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class MainActivity extends Activity {

    private static final int SLIDE_INTERVAL_MS = 8000;

    private ImageView ivDahuaPhoto;
    private TextView tvWeatherTemp, tvWeatherDesc, tvDahuaQuote;
    private List<File> photoFiles = new ArrayList<>();
    private int currentPhotoIndex = 0;
    private Handler handler = new Handler(Looper.getMainLooper());

    private final String[] quotes = {
        "🐾 大花：罐罐準備好了嗎？今天要追哪一部？",
        "🐾 小花：我也來陪看電視囉，記得摸摸我！",
        "🐾 大花：本喵正在巡視螢幕，請安心觀看。",
        "🐾 小花：沙發最舒服的位置先被我佔走啦～",
        "🐾 大花：看電視記得配點零食（分我一口）。",
        "🐾 小花：今天天氣不錯，一起窩在客廳吧！"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        ivDahuaPhoto = findViewById(R.id.iv_dahua_photo);
        tvWeatherTemp = findViewById(R.id.tv_weather_temp);
        tvWeatherDesc = findViewById(R.id.tv_weather_desc);
        tvDahuaQuote = findViewById(R.id.tv_dahua_quote);

        tvWeatherDesc.setText("桃園市桃園區");

        setupButton(R.id.btn_hgtv, "#0284C7", new String[]{"hgtv"}, "HGTV");
        setupButton(R.id.btn_youtube, "#DC2626", new String[]{"youtube.tv", "youtube"}, "YouTube");
        setupButton(R.id.btn_filemanager, "#B45309", new String[]{"file", "explorer", "cx"}, "File Manager");
        setupButton(R.id.btn_pikpak, "#2563EB", new String[]{"pikpak"}, "PikPak");

        Button btnAll = findViewById(R.id.btn_all_apps);
        applyFocusStyle(btnAll, "#334155");
        btnAll.setOnClickListener(v -> showAllAppsDialog());

        Button btnSettings = findViewById(R.id.btn_settings);
        applyFocusStyle(btnSettings, "#475569");
        btnSettings.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception e) {
                Toast.makeText(this, "無法開啟設定", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btn_hgtv).requestFocus();
        checkPhotoPermission();
        fetchTaoyuanWeather();
        startPhotoSlideshow();
    }

    private void checkPhotoPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES}, 101);
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 101);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 101 && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadDahuaPhotos();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        tvDahuaQuote.setText(quotes[new Random().nextInt(quotes.length)]);
        loadDahuaPhotos();
        fetchTaoyuanWeather();
    }

    private void setupButton(int btnId, String baseColor, String[] keywords, String appLabel) {
        Button btn = findViewById(btnId);
        applyFocusStyle(btn, baseColor);
        btn.setOnClickListener(v -> launchAppByKeyword(keywords, appLabel));
    }

    private void applyFocusStyle(Button btn, String normalHex) {
        btn.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.setBackgroundColor(Color.parseColor("#F59E0B"));
                ((Button) v).setTextColor(Color.BLACK);
                v.animate().scaleX(1.07f).scaleY(1.07f).setDuration(120).start();

                android.view.View catDahua = findViewById(R.id.iv_cat_dahua);
                if (catDahua != null) {
                    v.post(() -> {
                        float targetX = v.getX() + (v.getWidth() - catDahua.getWidth()) / 2f;
                        catDahua.animate().x(targetX).setDuration(180).start();
                    });
                }
            } else {
                v.setBackgroundColor(Color.parseColor(normalHex));
                ((Button) v).setTextColor(Color.WHITE);
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();
            }
        });
    }

    private void launchAppByKeyword(String[] keywords, String appLabel) {
        PackageManager pm = getPackageManager();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> pkgAppsList = pm.queryIntentActivities(mainIntent, 0);

        Intent leanbackIntent = new Intent(Intent.ACTION_MAIN, null);
        leanbackIntent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        pkgAppsList.addAll(pm.queryIntentActivities(leanbackIntent, 0));

        for (String kw : keywords) {
            for (ResolveInfo info : pkgAppsList) {
                String pkg = info.activityInfo.packageName.toLowerCase();
                String label = info.loadLabel(pm).toString().toLowerCase();
                if (pkg.contains(kw) || label.contains(kw)) {
                    Intent launch = pm.getLaunchIntentForPackage(info.activityInfo.packageName);
                    if (launch == null) {
                        launch = pm.getLeanbackLaunchIntentForPackage(info.activityInfo.packageName);
                    }
                    if (launch != null) {
                        startActivity(launch);
                        return;
                    }
                }
            }
        }
        Toast.makeText(this, "找不到 " + appLabel + "，請確認已安裝", Toast.LENGTH_SHORT).show();
    }

    private void showAllAppsDialog() {
        PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(intent, 0);
        if (apps.isEmpty()) {
            intent.removeCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            apps = pm.queryIntentActivities(intent, 0);
        }

        List<ResolveInfo> finalApps = apps;
        Collections.sort(finalApps, (a, b) -> a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
        String[] names = new String[finalApps.size()];
        for (int i = 0; i < finalApps.size(); i++) {
            names[i] = finalApps.get(i).loadLabel(pm).toString();
        }

        new AlertDialog.Builder(this)
            .setTitle("選擇應用程式")
            .setItems(names, (dialog, which) -> {
                String pkg = finalApps.get(which).activityInfo.packageName;
                Intent launch = pm.getLeanbackLaunchIntentForPackage(pkg);
                if (launch == null) launch = pm.getLaunchIntentForPackage(pkg);
                if (launch != null) startActivity(launch);
            })
            .show();
    }

    private void loadDahuaPhotos() {
        photoFiles.clear();
        File[] dirs = {
            new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Dahua"),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        };
        for (File dir : dirs) {
            if (dir.exists() && dir.isDirectory() && dir.listFiles() != null) {
                for (File f : dir.listFiles()) {
                    String name = f.getName().toLowerCase();
                    if (name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".webp")) {
                        photoFiles.add(f);
                    }
                }
            }
        }
        if (photoFiles.isEmpty()) {
            try (android.database.Cursor cursor = getContentResolver().query(
                    android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    new String[]{android.provider.MediaStore.Images.Media.DATA},
                    null, null, null)) {
                if (cursor != null) {
                    int col = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.DATA);
                    while (cursor.moveToNext()) {
                        String path = cursor.getString(col);
                        if (path != null) {
                            File f = new File(path);
                            if (f.exists()) photoFiles.add(f);
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        if (!photoFiles.isEmpty()) {
            showNextPhoto();
        }
    }

    private void showNextPhoto() {
        if (photoFiles.isEmpty()) return;
if (currentPhotoIndex >= photoFiles.size()) currentPhotoIndex = 0;
ivDahuaPhoto.setImageBitmap(BitmapFactory.decodeFile(photoFiles.get(currentPhotoIndex).getAbsolutePath()));
currentPhotoIndex++;
}
private void startPhotoSlideshow() {
handler.postDelayed(new Runnable() {
@Override
public void run() {
showNextPhoto();
handler.postDelayed(this, SLIDE_INTERVAL_MS);
}
}, SLIDE_INTERVAL_MS);
}
private void fetchTaoyuanWeather() {
new Thread(() -> {
try {
// 桃園市桃園區經緯度 (24.9936, 121.3010)
String b64 = "aHR0cHM6Ly9hcGkub3Blbi1tZXRlby5jb20vdjEvZm9yZWNhc3Q/bGF0aXR1ZGU9MjQuOTkzNiZsb25naXR1ZGU9MTIxLjMwMTAmY3VycmVudF93ZWF0aGVyPXRydWU=";
String apiUrl = new String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8);
HttpURLConnection conn = (HttpURLConnection) new URL(apiUrl).openConnection();
conn.setConnectTimeout(5000);
BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
StringBuilder sb = new StringBuilder();
String line;
while ((line = reader.readLine()) != null) sb.append(line);
reader.close();
JSONObject current = new JSONObject(sb.toString()).getJSONObject("current_weather");
double temp = current.getDouble("temperature");
int code = current.getInt("weathercode");
String status = (code == 0) ? "晴朗無雲" : (code <= 3) ? "多雲時晴" : (code >= 51) ? "有雨記得帶傘" : "陰天舒適";
handler.post(() -> {
tvWeatherTemp.setText(String.format("%.1f°C", temp));
tvWeatherDesc.setText("桃園市桃園區・" + status);
});
} catch (Exception e) {
handler.post(() -> tvWeatherDesc.setText("桃園市桃園區・更新中"));
}
}).start();
}
}
