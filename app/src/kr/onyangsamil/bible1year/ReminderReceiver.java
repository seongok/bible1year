package kr.onyangsamil.bible1year;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 알람 시각, 휴대폰을 다시 켰을 때, 앱을 업데이트했을 때, 시간·시간대가 바뀌었을 때 불립니다.
 * 알람 시각이면 알림을 띄우고, 어느 경우든 다음 알람을 다시 예약합니다.
 */
public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && Reminder.ACTION_FIRE.equals(intent.getAction())) {
            Reminder.fire(context);
        }
        Reminder.schedule(context);
    }
}
