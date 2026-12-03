package kr.onyangsamil.bible1year;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * 성경 1년 1독 챌린지.
 * 화면은 assets/index.html 이 그리고, 이 액티비티는 WebView 와 저장소(SharedPreferences)만 맡습니다.
 * 상태바·내비게이션바 색은 테마(res/values/styles.xml, res/values-v27/styles.xml)에서 정합니다.
 */
public class MainActivity extends Activity {
    private static final String PREFS = "bible1year";
    private static final String KEY_STATE = "state";
    private static final String START_PAGE = "file:///android_asset/index.html";
    private static final int BG = 0xFFFFFFFF;
    private static final int NAVY = 0xFF1E2A43;
    private static final String PERM_NOTIF = "android.permission.POST_NOTIFICATIONS";
    private static final int REQ_NOTIF = 7;
    private static final int REQ_READER = 8;

    private WebView web;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashRecorder.install(getApplicationContext());
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        // 지난번에 앱이 오류로 멈췄다면 그 내용을 먼저 보여줍니다 (사진 찍어 보내기 쉽게).
        String trace = CrashRecorder.lastTrace(this);
        if (trace != null) {
            showCrashReport(trace);
            return;
        }

        try {
            web = new WebView(this);
        } catch (Throwable t) {
            // 'Android System WebView' 앱이 꺼져 있거나 업데이트 중인 휴대폰
            showMessage("화면을 띄우지 못했어요",
                    "휴대폰의 'Android System WebView' 앱이 꺼져 있거나 업데이트 중일 수 있어요.\n"
                            + "Play 스토어에서 업데이트한 뒤 다시 열어 주세요.\n\n" + t);
            return;
        }
        web.setBackgroundColor(BG);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setHapticFeedbackEnabled(false);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);      // file:///android_asset 은 이 설정과 상관없이 열립니다.
        s.setAllowContentAccess(false);
        disableForceDark(s);

        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl().toString());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url);
            }
        });
        web.setWebChromeClient(new WebChromeClient());
        setContentView(web);
        web.loadUrl(START_PAGE);
    }

    // 다크 모드에서도 진도표와 같은 흰 바탕 유지 (꾸밈 기능이라 실패해도 앱은 계속 동작)
    @SuppressWarnings("deprecation")
    private static void disableForceDark(WebSettings s) {
        try {
            if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false);
            else if (Build.VERSION.SDK_INT >= 29) s.setForceDark(WebSettings.FORCE_DARK_OFF);
        } catch (Throwable ignored) {
        }
    }

    // 앱 안의 페이지만 WebView 에서 열고, 성경 본문 링크는 휴대폰 브라우저로 엽니다.
    private boolean handleUrl(String url) {
        if (url == null) return true;
        if (url.startsWith("file:///android_asset/")) return false;
        openExternal(url);
        return true;
    }

    private void openExternal(String url) {
        if (url == null) return;
        Uri uri = Uri.parse(url);
        String scheme = uri.getScheme();
        if (!"http".equals(scheme) && !"https".equals(scheme)) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "링크를 열 브라우저가 없어요", Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (web == null) {
            super.onBackPressed();
            return;
        }
        // 열린 카드(상세·설정)가 있으면 먼저 닫고, 없으면 앱을 닫습니다.
        web.evaluateJavascript("(window.handleBack && window.handleBack()) ? 'y' : 'n'", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (!"\"y\"".equals(value)) MainActivity.super.onBackPressed();
            }
        });
    }

    // 안드로이드 13 이상: 알림 허용 창의 결과를 화면에 알려줍니다.
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_NOTIF || web == null) return;
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        web.evaluateJavascript("window.onAlarmPermission && window.onAlarmPermission(" + granted + ")", null);
    }

    // 본문 보기 화면에서 '읽음 체크'를 누르고 돌아오면 그날을 체크합니다.
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_READER || resultCode != RESULT_OK || data == null || web == null) return;
        int day = data.getIntExtra(ReaderActivity.RESULT_DAY, 0);
        if (day > 0) web.evaluateJavascript("window.onReaderDone && window.onReaderDone(" + day + ")", null);
    }

    private void openNotificationSettings() {
        Intent i;
        if (Build.VERSION.SDK_INT >= 26) {
            i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        } else {
            i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
        }
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "휴대폰 설정 > 애플리케이션에서 알림을 켜 주세요", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
            // 날짜가 바뀐 뒤 앱으로 돌아오면 TODAY 를 다시 계산
            web.evaluateJavascript("window.refreshToday && window.refreshToday()", null);
        }
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("AndroidBridge");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /* ---------- 오류 안내 화면 (WebView 없이 기본 위젯으로) ---------- */

    private void showCrashReport(final String trace) {
        LinearLayout box = column();
        box.addView(label("앱이 지난번에 오류로 멈췄어요", 20, true, NAVY));
        box.addView(label("아래 내용을 화면 캡처하거나 [오류 내용 복사]를 눌러 만든 분께 보내 주세요. "
                + "[다시 시작]을 누르면 앱을 다시 엽니다.", 14, false, 0xFF5A6070));

        TextView detail = label(trace, 11, false, 0xFF333333);
        detail.setTypeface(Typeface.MONOSPACE);
        detail.setTextIsSelectable(true);
        detail.setBackgroundColor(0xFFF6F1E6);
        detail.setPadding(dp(12), dp(12), dp(12), dp(12));
        box.addView(detail);

        Button copy = new Button(this);
        copy.setText("오류 내용 복사");
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("오류 내용", trace));
                Toast.makeText(MainActivity.this, "복사했어요", Toast.LENGTH_SHORT).show();
            }
        });
        box.addView(copy);

        Button restart = new Button(this);
        restart.setText("다시 시작");
        restart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CrashRecorder.clear(MainActivity.this);
                recreate();
            }
        });
        box.addView(restart);
        showScroll(box);
    }

    private void showMessage(String title, String body) {
        LinearLayout box = column();
        box.addView(label(title, 20, true, NAVY));
        box.addView(label(body, 14, false, 0xFF5A6070));
        showScroll(box);
    }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(28), dp(22), dp(28));
        return box;
    }

    private TextView label(String text, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, 0, 0, dp(14));
        return t;
    }

    private void showScroll(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.addView(box);
        setContentView(sv);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static String versionName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    /** index.html 에서 window.AndroidBridge 로 부르는 함수들 */
    private class Bridge {
        @JavascriptInterface
        public String load() {
            return prefs.getString(KEY_STATE, "");
        }

        @JavascriptInterface
        public void save(String value) {
            prefs.edit().putString(KEY_STATE, value == null ? "" : value).apply();
        }

        @JavascriptInterface
        public void openUrl(final String url) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    openExternal(url);
                }
            });
        }

        @JavascriptInterface
        public String version() {
            return versionName(MainActivity.this);
        }

        /**
         * 말씀 알람 저장: {"on":true,"time":"07:00","plan":{...}}
         * 돌려주는 값: ok · ask(알림 허용 창을 띄움) · off(휴대폰에서 이 앱 알림이 꺼짐) · error
         */
        @JavascriptInterface
        public String setAlarm(String json) {
            try {
                JSONObject o = new JSONObject(json);
                String time = o.optString("time", "07:00");
                int h = Integer.parseInt(time.substring(0, 2));
                int m = Integer.parseInt(time.substring(3, 5));
                JSONObject plan = o.optJSONObject("plan");
                Reminder.save(MainActivity.this, o.optBoolean("on", false), h, m, plan == null ? null : plan.toString());
                Reminder.schedule(MainActivity.this);
            } catch (Exception e) {
                return "error";
            }
            if (!Reminder.isOn(MainActivity.this)) return "ok";
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(PERM_NOTIF) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        requestPermissions(new String[]{PERM_NOTIF}, REQ_NOTIF);
                    }
                });
                return "ask";
            }
            return Reminder.notificationsEnabled(MainActivity.this) ? "ok" : "off";
        }

        /**
         * 본문 보기 화면 열기: {"day":1,"index":0,"done":false,"sub":"1월 1일 (금) · 1일차",
         *  "chapters":[{"title":"창세기 1장","url":"https://www.bskorea.or.kr/..."}, ...]}
         */
        @JavascriptInterface
        public void openReader(final String json) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        JSONObject o = new JSONObject(json);
                        JSONArray chs = o.getJSONArray("chapters");
                        String[] titles = new String[chs.length()];
                        String[] urls = new String[chs.length()];
                        for (int i = 0; i < chs.length(); i++) {
                            JSONObject c = chs.getJSONObject(i);
                            titles[i] = c.getString("title");
                            urls[i] = c.getString("url");
                        }
                        Intent i = new Intent(MainActivity.this, ReaderActivity.class)
                                .putExtra(ReaderActivity.EXTRA_TITLES, titles)
                                .putExtra(ReaderActivity.EXTRA_URLS, urls)
                                .putExtra(ReaderActivity.EXTRA_INDEX, o.optInt("index", 0))
                                .putExtra(ReaderActivity.EXTRA_DAY, o.optInt("day", 0))
                                .putExtra(ReaderActivity.EXTRA_DONE, o.optBoolean("done", false))
                                .putExtra(ReaderActivity.EXTRA_SUB, o.optString("sub", ""));
                        startActivityForResult(i, REQ_READER);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "본문을 열지 못했어요", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        /** 진도표가 바뀌었거나 앱을 열 때: 날짜별 알림 내용을 새로 받고 알람을 다시 예약 */
        @JavascriptInterface
        public void updatePlan(String planJson) {
            Reminder.savePlan(MainActivity.this, planJson);
            Reminder.schedule(MainActivity.this);
        }

        @JavascriptInterface
        public void openNotifSettings() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    openNotificationSettings();
                }
            });
        }
    }

    /** 앱이 오류로 멈추면 원인을 저장해 두었다가 다음 실행 때 보여줍니다. */
    static final class CrashRecorder implements Thread.UncaughtExceptionHandler {
        private static final String FILE = "bible1year_crash";
        private static final String KEY = "trace";
        private final Context app;
        private final Thread.UncaughtExceptionHandler next;

        private CrashRecorder(Context app, Thread.UncaughtExceptionHandler next) {
            this.app = app;
            this.next = next;
        }

        static void install(Context app) {
            Thread.UncaughtExceptionHandler cur = Thread.getDefaultUncaughtExceptionHandler();
            if (cur instanceof CrashRecorder) return;
            Thread.setDefaultUncaughtExceptionHandler(new CrashRecorder(app, cur));
        }

        static String lastTrace(Context c) {
            return c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null);
        }

        static void clear(Context c) {
            c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().remove(KEY).commit();
        }

        @Override
        public void uncaughtException(Thread t, Throwable e) {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String head = "앱 v" + versionName(app) + " · Android " + Build.VERSION.RELEASE
                        + " (API " + Build.VERSION.SDK_INT + ") · " + Build.MANUFACTURER + " " + Build.MODEL;
                app.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                        .putString(KEY, head + "\n\n" + sw).commit();
            } catch (Throwable ignored) {
            }
            if (next != null) {
                next.uncaughtException(t, e);
            } else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        }
    }
}
