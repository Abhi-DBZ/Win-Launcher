package demo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.service.media.MediaBrowserService;
import java.util.ArrayList;
import java.util.List;

/** A made-up music player: it "plays" silent songs and shares its library, as many players do. */
public class TunesService extends MediaBrowserService {
    static final String[][] SONGS = {
        {"Paper Lanterns", "The Harbour Lights"}, {"Slow Tide", "Mira Vale"}, {"Northbound", "Copper Field"},
        {"Glass Garden", "Mira Vale"}, {"Sunday Static", "Low Orbit"}, {"Velvet Morning", "The Harbour Lights"},
        {"Little Satellites", "Low Orbit"}, {"Warm Asphalt", "Copper Field"}};
    private MediaSession session;

    private int cover(int i) { return getResources().getIdentifier("cover" + (i % 6), "drawable", getPackageName()); }
    private Uri art(int i) { return Uri.parse("android.resource://" + getPackageName() + "/" + cover(i)); }

    @Override public void onCreate() {
        super.onCreate();
        session = new MediaSession(this, "Tunes");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { startForegroundService(new Intent(TunesService.this, TunesService.class)); }
        });
        setSessionToken(session.getSessionToken());
        load(PlaybackState.STATE_NONE);  // the last song and queue, ready but not playing
    }

    private void load(int state) {
        List<MediaSession.QueueItem> queue = new ArrayList<>();
        for (int i = 0; i < SONGS.length; i++)
            queue.add(new MediaSession.QueueItem(new MediaDescription.Builder().setMediaId("s" + i).setTitle(SONGS[i][0]).setSubtitle(SONGS[i][1]).build(), i));
        session.setQueue(queue);
        session.setMetadata(new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, SONGS[0][0]).putString(MediaMetadata.METADATA_KEY_ARTIST, SONGS[0][1])
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "Evening Post").putLong(MediaMetadata.METADATA_KEY_DURATION, 227000)
            .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, BitmapFactory.decodeResource(getResources(), cover(0))).build());
        session.setPlaybackState(new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_PLAY_FROM_MEDIA_ID | PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM)
            .setActiveQueueItemId(0).setState(state, 84000, 1f).build());
        session.setActive(true);
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        load(PlaybackState.STATE_PLAYING);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("p", "Playing", NotificationManager.IMPORTANCE_LOW));
        startForeground(7, new Notification.Builder(this, "p").setSmallIcon(getResources().getIdentifier("fg", "drawable", getPackageName()))
            .setContentTitle(SONGS[0][0]).setContentText(SONGS[0][1])
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())).build());
        return START_STICKY;
    }

    @Override public BrowserRoot onGetRoot(String pkg, int uid, Bundle hints) { return new BrowserRoot("root", null); }

    private MediaBrowser.MediaItem folder(String id, String title, String sub, int art) {
        MediaDescription.Builder b = new MediaDescription.Builder().setMediaId(id).setTitle(title).setSubtitle(sub);
        if (art >= 0) b.setIconUri(art(art));
        return new MediaBrowser.MediaItem(b.build(), MediaBrowser.MediaItem.FLAG_BROWSABLE);
    }

    @Override public void onLoadChildren(String parent, Result<List<MediaBrowser.MediaItem>> result) {
        List<MediaBrowser.MediaItem> out = new ArrayList<>();
        switch (parent) {
            case "root":
                out.add(folder("playlists", "Playlists", null, -1));
                out.add(folder("mixes", "Made for you", null, -1));
                out.add(folder("recents", "Recents", null, -1));
                break;
            case "playlists":
                out.add(folder("p0", "Liked songs", "312 songs", 0));
                out.add(folder("p1", "Road trip", "48 songs", 1));
                out.add(folder("p2", "Late night", "22 songs", 2));
                break;
            case "mixes":
                out.add(folder("m0", "Daily mix 1", "Mira Vale, Low Orbit and more", 3));
                out.add(folder("m1", "Daily mix 2", "Copper Field, The Harbour Lights", 4));
                out.add(folder("m2", "New this week", "24 songs", 5));
                break;
            default:
                for (int i = 0; i < SONGS.length; i++)
                    out.add(new MediaBrowser.MediaItem(new MediaDescription.Builder().setMediaId("s" + i).setTitle(SONGS[i][0]).setSubtitle(SONGS[i][1]).build(),
                        MediaBrowser.MediaItem.FLAG_PLAYABLE));
        }
        result.sendResult(out);
    }
}
