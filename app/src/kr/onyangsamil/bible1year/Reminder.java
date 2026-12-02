package kr.onyangsamil.bible1year;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 말씀 알람: 매일 정한 시간에 오늘 읽을 말씀을 알림으로 보여줍니다.
 * 날짜별 알림 내용은 화면(index.html)이 만들어 넘겨 주고(alarm_plan),
 * 여기서는 알람 예약과, 알람 시각에 체크 기록을 보고 알릴지 정하는 일만 합니다.
 */
final class Reminder {
    static final String ACTION_FIRE = "kr.onyangsamil.bible1year.REMINDER";

    private static final String PREFS = "bible1year";        // MainActivity 와 같은 저장소
    private static final String KEY_STATE = "state";
    private static final String KEY_ON = "alarm_on";
    private static final String KEY_H = "alarm_h";
    private static final String KEY_M = "alarm_m";
    private static final String KEY_PLAN = "alarm_plan";
    private static final String CHANNEL = "daily_reading";
    private static final int NOTIFY_ID = 1;
    private static final int NAVY = 0xFF1E2A43;

    private Reminder() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static void save(Context c, boolean on, int hour, int minute, String planJson) {
        SharedPreferences.Editor e = prefs(c).edit()
                .putBoolean(KEY_ON, on)
                .putInt(KEY_H, hour)
                .putInt(KEY_M, minute);
        if (planJson != null) e.putString(KEY_PLAN, planJson);
        e.commit();
    }

    static void savePlan(Context c, String planJson) {
        if (planJson != null) prefs(c).edit().putString(KEY_PLAN, planJson).commit();
    }

    static boolean isOn(Context c) {
        return prefs(c).getBoolean(KEY_ON, false);
    }

    static boolean notificationsEnabled(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm == null || nm.areNotificationsEnabled();
    }

    private static PendingIntent firePending(Context c) {
        Intent i = new Intent(c, ReminderReceiver.class).setAction(ACTION_FIRE);
        return PendingIntent.getBroadcast(c, 100, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** 다음 알람 시각(오늘 그 시간이 지났으면 내일)으로 예약합니다. 알람이 꺼져 있으면 예약을 지웁니다. */
    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = firePending(c);
        am.cancel(pi);
        SharedPreferences p = prefs(c);
        if (!p.getBoolean(KEY_ON, false)) return;

        Calendar at = Calendar.getInstance();
        at.set(Calendar.HOUR_OF_DAY, p.getInt(KEY_H, 7));
        at.set(Calendar.MINUTE, p.getInt(KEY_M, 0));
        at.set(Calendar.SECOND, 0);
        at.set(Calendar.MILLISECOND, 0);
        if (at.getTimeInMillis() <= System.currentTimeMillis() + 1000) at.add(Calendar.DAY_OF_YEAR, 1);
        long t = at.getTimeInMillis();
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);   // 정확한 알람이 막힌 휴대폰: 몇 분 늦을 수 있음
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
        }
    }

    /** 알람 시각: 오늘 내용을 찾아 알림을 띄웁니다. */
    static void fire(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean(KEY_ON, false)) return;
        try {
            JSONObject plan = new JSONObject(p.getString(KEY_PLAN, "{}"));
            JSONObject days = plan.optJSONObject("days");
            if (days == null) return;
            Calendar now = Calendar.getInstance();
            String key = String.format(Locale.US, "%04d-%02d-%02d",
                    now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH));
            JSONArray e = days.optJSONArray(key);
            if (e == null) return;                     // 이 해 진도가 끝난 뒤

            String kind = e.optString(0);
            int day = e.optInt(1);
            int past = e.optInt(2);
            String title = e.optString(3);
            String text = e.optString(4);
            Set<Integer> done = checkedDays(p, plan.optInt("year"));
            int behind = 0;
            for (int d = 1; d <= past; d++) if (!done.contains(d)) behind++;

            if ("d".equals(kind)) {
                if (done.contains(day)) return;        // 오늘 말씀을 벌써 읽었으면 알리지 않음
                if (behind > 0) text = text + " · 밀린 말씀 " + behind + "일";
            } else if ("s".equals(kind) || "e".equals(kind)) {
                if (behind == 0) return;               // 주일·보충 기간: 밀린 말씀이 있을 때만
                text = text.replace("{n}", String.valueOf(behind));
            }
            post(c, title, text);
        } catch (Exception ignored) {
        }
    }

    private static Set<Integer> checkedDays(SharedPreferences p, int year) {
        Set<Integer> s = new HashSet<Integer>();
        try {
            JSONObject st = new JSONObject(p.getString(KEY_STATE, "{}"));
            JSONObject checks = st.optJSONObject("checks");
            if (checks == null) return s;
            for (String x : checks.optString(String.valueOf(year), "").split(",")) {
                x = x.trim();
                if (x.length() > 0) s.add(Integer.valueOf(x));
            }
        } catch (Exception ignored) {
        }
        return s;
    }

    @SuppressWarnings("deprecation")
    private static void post(Context c, String title, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "매일 말씀 알림", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("정해 둔 시간에 오늘 읽을 말씀을 알려 드려요");
            nm.createNotificationChannel(ch);
            b = new Notification.Builder(c, CHANNEL);
        } else {
            b = new Notification.Builder(c)
                    .setPriority(Notification.PRIORITY_HIGH)
                    .setDefaults(Notification.DEFAULT_ALL);
        }
        Intent open = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.setSmallIcon(R.drawable.ic_stat_bible)
                .setColor(NAVY)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setShowWhen(true);
        try {
            nm.notify(NOTIFY_ID, b.build());
        } catch (SecurityException ignored) {
            // 알림 권한이 없는 경우
        }
    }
}
