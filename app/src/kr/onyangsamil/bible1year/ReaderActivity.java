package kr.onyangsamil.bible1year;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

/**
 * 앱 안에서 대한성서공회 개역개정 본문을 보여주는 화면.
 * 본문은 대한성서공회 홈페이지를 그대로 불러오고(복사해 두지 않음), 화면에서는 머리말·옆 메뉴를 숨겨 본문만 크게 보여줍니다.
 * 위: 장 제목 · 글자 크기 / 아래: 이전 장 · 다음 장 (그날 마지막 장에서는 '읽음 체크')
 */
public class ReaderActivity extends Activity {
    static final String EXTRA_TITLES = "titles";
    static final String EXTRA_URLS = "urls";
    static final String EXTRA_INDEX = "index";
    static final String EXTRA_DAY = "day";
    static final String EXTRA_SUB = "sub";
    static final String EXTRA_DONE = "done";
    static final String RESULT_DAY = "checkDay";

    private static final String ALLOWED = "https://www.bskorea.or.kr/";
    private static final String HOST = "www.bskorea.or.kr";
    private static final int NAVY = 0xFF1E2A43;
    private static final int GOLD = 0xFF98661A;
    private static final int SUB = 0xFF687084;
    private static final int LINE = 0xFFE8E0D1;
    private static final int[] SIZES = {16, 18, 20, 23, 26};
    private static final String KEY_SIZE = "reader_size";

    private WebView web;
    private TextView titleView;
    private TextView subView;
    private Button prevBtn;
    private Button nextBtn;
    private ProgressBar progress;
    private View errorBox;
    private String[] titles;
    private String[] urls;
    private String sub;
    private int index;
    private int day;
    private int sizeIdx;
    private boolean done;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent in = getIntent();
        titles = in.getStringArrayExtra(EXTRA_TITLES);
        urls = in.getStringArrayExtra(EXTRA_URLS);
        if (titles == null || urls == null || urls.length == 0 || titles.length != urls.length) {
            finish();
            return;
        }
        for (String u : urls) {
            if (u == null || !u.startsWith(ALLOWED)) { finish(); return; }   // 대한성서공회 주소만 엽니다
        }
        index = Math.max(0, Math.min(in.getIntExtra(EXTRA_INDEX, 0), urls.length - 1));
        day = in.getIntExtra(EXTRA_DAY, 0);
        done = in.getBooleanExtra(EXTRA_DONE, false);
        sub = in.getStringExtra(EXTRA_SUB);
        if (sub == null) sub = "";
        prefs = getSharedPreferences("bible1year", MODE_PRIVATE);
        sizeIdx = Math.max(0, Math.min(prefs.getInt(KEY_SIZE, 1), SIZES.length - 1));

        setContentView(buildLayout());
        load(index);
    }

    /* ---------- 화면 구성 ---------- */

    private View buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        // 위쪽: 닫기 · 장 제목 · 글자 크기
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(4), dp(6), dp(6), dp(6));

        Button close = iconButton("✕", "닫기");
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        top.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout heads = new LinearLayout(this);
        heads.setOrientation(LinearLayout.VERTICAL);
        heads.setPadding(dp(4), 0, dp(4), 0);
        titleView = new TextView(this);
        titleView.setTextColor(0xFF101C38);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        subView = new TextView(this);
        subView.setTextColor(SUB);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        heads.addView(titleView);
        heads.addView(subView);
        top.addView(heads, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button smaller = iconButton("가−", "글자 작게");
        smaller.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                changeSize(-1);
            }
        });
        Button bigger = iconButton("가+", "글자 크게");
        bigger.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                changeSize(1);
            }
        });
        top.addView(smaller, new LinearLayout.LayoutParams(dp(48), dp(44)));
        top.addView(bigger, new LinearLayout.LayoutParams(dp(48), dp(44)));
        root.addView(top);
        root.addView(line());

        // 가운데: 본문
        FrameLayout body = new FrameLayout(this);
        web = new WebView(this);
        setupWebView();
        body.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setIndeterminate(false);
        progress.setProgressTintList(ColorStateList.valueOf(GOLD));
        body.addView(progress, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4), Gravity.TOP));

        errorBox = buildErrorBox();
        errorBox.setVisibility(View.GONE);
        body.addView(errorBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        root.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 아래쪽: 이전 장 · 다음 장 / 읽음 체크
        root.addView(line());
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(dp(14), dp(10), dp(14), dp(12));
        prevBtn = pillButton("◀  이전 장", false);
        prevBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (index > 0) load(index - 1);
            }
        });
        nextBtn = pillButton("다음 장  ▶", true);
        nextBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onNext();
            }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(50), 1f);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(50), 1.35f);
        lp2.leftMargin = dp(10);
        bottom.addView(prevBtn, lp1);
        bottom.addView(nextBtn, lp2);
        root.addView(bottom);
        return root;
    }

    private View buildErrorBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(28), dp(20), dp(28), dp(20));
        TextView msg = new TextView(this);
        msg.setText("본문을 불러오지 못했어요.\n인터넷 연결을 확인해 주세요.");
        msg.setTextColor(0xFF39445E);
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        msg.setGravity(Gravity.CENTER);
        msg.setLineSpacing(0, 1.3f);
        box.addView(msg);
        Button retry = pillButton("다시 시도", true);
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load(index);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(160), dp(48));
        lp.topMargin = dp(18);
        box.addView(retry, lp);
        box.setBackgroundColor(Color.WHITE);
        return box;
    }

    @SuppressWarnings("deprecation")
    private void setupWebView() {
        web.setBackgroundColor(Color.WHITE);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);          // 각주(1), 2) …) 펼치기에 필요
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        s.setUseWideViewPort(false);           // 휴대폰 화면 너비로 바로 배치 (PC 화면처럼 넓게 그렸다가 줄이지 않음)
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        try {
            if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false);
            else if (Build.VERSION.SDK_INT >= 29) s.setForceDark(WebSettings.FORCE_DARK_OFF);
        } catch (Throwable ignored) {
        }
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(Uri.parse(url));
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                tidy();
                reveal();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                tidy();
                reveal();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) showError();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int p) {
                progress.setProgress(p);
                progress.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
            }
        });
    }

    /* ---------- 동작 ---------- */

    private void load(int i) {
        index = i;
        titleView.setText(titles[i]);
        String count = (i + 1) + "/" + urls.length;
        subView.setText((sub.length() > 0 ? sub + " · " : "") + count + " · 대한성서공회 개역개정");
        prevBtn.setEnabled(i > 0);
        prevBtn.setAlpha(i > 0 ? 1f : 0.35f);
        boolean last = i == urls.length - 1;
        nextBtn.setText(last ? (done ? "닫기" : "✓  읽음 체크") : "다음 장  ▶");
        errorBox.setVisibility(View.GONE);
        web.setAlpha(0f);
        web.loadUrl(urls[i]);
    }

    private void onNext() {
        if (index < urls.length - 1) {
            load(index + 1);
            return;
        }
        if (!done && day > 0) {
            setResult(RESULT_OK, new Intent().putExtra(RESULT_DAY, day));
        }
        finish();
    }

    private void changeSize(int delta) {
        int n = Math.max(0, Math.min(sizeIdx + delta, SIZES.length - 1));
        if (n == sizeIdx) {
            Toast.makeText(this, delta > 0 ? "가장 큰 글자예요" : "가장 작은 글자예요", Toast.LENGTH_SHORT).show();
            return;
        }
        sizeIdx = n;
        prefs.edit().putInt(KEY_SIZE, n).apply();
        tidy();
    }

    // 대한성서공회 페이지에서 머리말·옆 메뉴를 숨기고 본문만 크게 보이게 함
    private void tidy() {
        int fs = SIZES[sizeIdx];
        String css =
                "#bible_header,.rightCont,.paging,.titleBg,#voice1,a[href*=korbibclip],a[onclick*=preCheck],a[onclick*=nextCheck]{display:none!important}"
                + "html,body{min-width:0!important;width:auto!important;margin:0!important;padding:0!important;background:#fff!important;overflow-x:hidden!important}"
                + "#bible_wrap,#bible_content,.leftCont{width:auto!important;max-width:none!important;min-width:0!important;float:none!important;margin:0!important;padding:0!important;border:0!important;background:none!important}"
                + ".leftCont{padding:12px 18px 40px!important}"
                + ".bible_read{font-size:" + fs + "px!important;line-height:1.85!important;color:#101c38!important;word-break:keep-all!important;width:auto!important}"
                + ".bible_read .number{color:#98661a!important;font-size:" + Math.round(fs * 0.72f) + "px!important;font-weight:700!important}"
                + ".bible_read .chapNum{font-size:" + (fs + 3) + "px!important;font-weight:800!important;color:#101c38!important}"
                + ".bible_read .smallTitle{font-size:" + (fs - 2) + "px!important;font-weight:800!important;color:#98661a!important}"
                + ".bible_read b{font-size:13px!important;color:#687084!important}"
                + ".bible_read span[style*='376BCB']{color:inherit!important}";
        String js = "(function(){var s=document.getElementById('b1y-reader');"
                + "if(!s){s=document.createElement('style');s.id='b1y-reader';(document.head||document.documentElement).appendChild(s);}"
                + "s.textContent=" + JSONObject.quote(css) + ";})();";
        web.evaluateJavascript(js, null);
    }

    private void reveal() {
        if (errorBox.getVisibility() == View.VISIBLE) return;
        web.animate().alpha(1f).setDuration(150).start();
    }

    private void showError() {
        web.setAlpha(0f);
        progress.setVisibility(View.GONE);
        errorBox.setVisibility(View.VISIBLE);
    }

    // 대한성서공회 안의 이동만 이 화면에서, 다른 곳은 휴대폰 브라우저로
    private boolean handleUrl(Uri u) {
        if (u != null && "https".equals(u.getScheme()) && HOST.equals(u.getHost())) return false;
        if (u != null && ("http".equals(u.getScheme()) || "https".equals(u.getScheme()))) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            } catch (ActivityNotFoundException ignored) {
            }
        }
        return true;
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /* ---------- 모양 ---------- */

    private Button iconButton(String text, String label) {
        Button b = new Button(this);
        b.setText(text);
        b.setContentDescription(label);
        b.setAllCaps(false);
        b.setTextColor(NAVY);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setStateListAnimator(null);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(22));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x221E2A43), null, mask));
        return b;
    }

    private Button pillButton(String text, boolean filled) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(13));
        if (filled) {
            g.setColor(NAVY);
            b.setTextColor(Color.WHITE);
        } else {
            g.setColor(Color.WHITE);
            g.setStroke(dp(1), NAVY);
            b.setTextColor(NAVY);
        }
        Drawable bg = new RippleDrawable(ColorStateList.valueOf(filled ? 0x33FFFFFF : 0x221E2A43), g, null);
        b.setBackground(bg);
        return b;
    }

    private View line() {
        View v = new View(this);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2 + 1)));
        return v;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
