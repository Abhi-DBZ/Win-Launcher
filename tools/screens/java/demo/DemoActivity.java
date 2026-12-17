package demo;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

/** A demo app's only screen. "title" and "text" extras post a notification; the music app starts playing. */
public class DemoActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this);
        t.setText(getApplicationInfo().loadLabel(getPackageManager()));
        t.setTextSize(32);
        t.setPadding(60, 160, 60, 60);
        setContentView(t);
        Intent i = getIntent();
        if (i.hasExtra("title")) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("m", "Messages", NotificationManager.IMPORTANCE_LOW));
            nm.notify(i.getIntExtra("id", 1), new Notification.Builder(this, "m")
                .setSmallIcon(getResources().getIdentifier("fg", "drawable", getPackageName()))
                .setContentTitle(i.getStringExtra("title")).setContentText(i.getStringExtra("text"))
                .setShowWhen(true).build());
            finish();
        }
        if (getPackageName().equals("demo.tunes")) startForegroundService(new Intent(this, TunesService.class));
    }
}
