package demo;

import android.app.Activity;
import android.content.ContentProviderOperation;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.TimeZone;

/** Fills the test phone with made-up people, calls, messages, events and photos. Numbers are from the 555-01xx range kept for fiction. */
public class SeedActivity extends Activity {
    static final String TAG = "DemoSeed";
    private static boolean started;
    static final String[] NAMES = {"Maya Chen", "Nora Lind", "Oliver Grant", "Priya Desai", "Theo Martin", "Ana Costa", "Ben Walker", "Clara Novak",
        "Daniel Reyes", "Elif Kaya", "Felix Braun", "Grace Okoro", "Hugo Silva", "Isla Moore", "Jonas Berg", "Kira Sato", "Leo Rossi", "Zoe Adams"};

    interface Job { void run() throws Exception; }
    private void step(String name, Job j) {
        try { j.run(); Log.i(TAG, name + " ok"); } catch (Throwable t) { Log.e(TAG, name + " failed", t); }
    }
    static String number(int i) { return "+120255501" + String.format("%02d", 10 + i); }
    private byte[] read(InputStream in) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[65536]; int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close(); return o.toByteArray();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (started) return;  // the screen can be made twice; the data only once
        started = true;
        new Thread(() -> {
            step("contacts", this::contacts);
            step("calls", this::calls);
            step("sms", this::sms);
            step("calendar", this::calendar);
            step("photos", this::photos);
            Log.i(TAG, "ALL DONE");
        }).start();
    }

    private void contacts() throws Exception {
        for (int i = 0; i < NAMES.length; i++) {
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();
            ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null).withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .withValue(ContactsContract.RawContacts.STARRED, i < 6 ? 1 : 0).build());
            Uri data = ContactsContract.Data.CONTENT_URI; String raw = ContactsContract.Data.RAW_CONTACT_ID, mime = ContactsContract.Data.MIMETYPE;
            ops.add(ContentProviderOperation.newInsert(data).withValueBackReference(raw, 0).withValue(mime, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, NAMES[i]).build());
            ops.add(ContentProviderOperation.newInsert(data).withValueBackReference(raw, 0).withValue(mime, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number(i)).withValue(ContactsContract.CommonDataKinds.Phone.TYPE, 2).build());
            ops.add(ContentProviderOperation.newInsert(data).withValueBackReference(raw, 0).withValue(mime, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, NAMES[i].toLowerCase().replace(' ', '.') + "@example.com").withValue(ContactsContract.CommonDataKinds.Email.TYPE, 1).build());
            byte[] face = null;
            try { face = read(getAssets().open("faces/" + i + ".jpg")); } catch (Exception none) { }
            if (face != null) ops.add(ContentProviderOperation.newInsert(data).withValueBackReference(raw, 0).withValue(mime, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, face).build());
            getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
        }
        StringBuilder s = new StringBuilder();
        try (Cursor c = getContentResolver().query(ContactsContract.Contacts.CONTENT_URI, new String[]{"_id", "lookup", "display_name"}, null, null, "_id")) {
            while (c.moveToNext()) s.append(ContactsContract.Contacts.getLookupUri(c.getLong(0), c.getString(1))).append('\t').append(c.getString(2)).append('\n');
        }
        try (FileOutputStream f = new FileOutputStream(new File(getFilesDir(), "people.tsv"))) { f.write(s.toString().getBytes("UTF-8")); }
    }

    private void calls() {
        int[][] list = {{0, 2, 35, 310}, {1, 1, 95, 128}, {4, 3, 180, 0}, {2, 2, 300, 64}, {0, 1, 1500, 845}, {5, 1, 1700, 92}, {7, 2, 3000, 210}};
        for (int[] x : list) {
            ContentValues v = new ContentValues();
            v.put(CallLog.Calls.NUMBER, number(x[0])); v.put(CallLog.Calls.TYPE, x[1]); v.put(CallLog.Calls.NEW, 0);
            v.put(CallLog.Calls.DATE, System.currentTimeMillis() - x[2] * 60000L); v.put(CallLog.Calls.DURATION, x[3]); v.put(CallLog.Calls.CACHED_NAME, NAMES[x[0]]);
            getContentResolver().insert(CallLog.Calls.CONTENT_URI, v);
        }
    }

    private void text(String who, boolean in, int minutesAgo, boolean read, String body) {
        ContentValues v = new ContentValues();
        v.put("address", who); v.put("body", body); v.put("date", System.currentTimeMillis() - minutesAgo * 60000L); v.put("read", read ? 1 : 0); v.put("seen", 1); v.put("type", in ? 1 : 2);
        Uri u = getContentResolver().insert(Uri.parse(in ? "content://sms/inbox" : "content://sms/sent"), v);
        Log.i(TAG, "sms " + u);
    }

    private void sms() {
        text("SHOPLY", true, 4100, true, "Weekend sale: 30% off all plants and pots. Shop till Sunday night.");
        text(number(7), true, 3050, true, "The photos turned out great, thank you!");
        text(number(5), false, 1560, true, "Landed! See you at the hotel.");
        text(number(5), true, 1550, true, "Perfect, dinner is at 8.");
        text("PARCELGO", true, 1440, true, "Your parcel arrives tomorrow between 9 and 11. Track it in the app.");
        text("NORTHBANK", true, 420, true, "Your account ending 4821 was debited 24.50 at Corner Cafe. Available balance 1,204.10");
        text(number(2), true, 250, true, "Band practice moved to Thursday, same place.");
        text(number(1), true, 130, true, "Did you book the train tickets?");
        text(number(1), false, 128, true, "Yes, 9:40 from platform 3.");
        text("CLOUDBOX", true, 46, false, "482913 is your verification code. It expires in 10 minutes.");
        text(number(0), true, 64, true, "Morning! Are we still on for the lake today?");
        text(number(0), false, 61, true, "Yes! The weather looks perfect.");
        text(number(0), true, 58, true, "Great, I'll bring the sandwiches and the blanket.");
        text(number(0), false, 55, true, "I'll get coffee on the way. Flat white?");
        text(number(0), true, 12, false, "You know me. See you at 12 by the boathouse!");
    }

    private void event(long cal, int day, int hour, int min, int length, String title, String place) {
        Calendar c = Calendar.getInstance(); c.add(Calendar.DATE, day); c.set(Calendar.HOUR_OF_DAY, hour); c.set(Calendar.MINUTE, min); c.set(Calendar.SECOND, 0);
        ContentValues v = new ContentValues();
        v.put("calendar_id", cal); v.put("title", title); v.put("eventLocation", place); v.put("dtstart", c.getTimeInMillis()); v.put("dtend", c.getTimeInMillis() + length * 60000L);
        v.put("eventTimezone", TimeZone.getDefault().getID());
        getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v);
    }

    private void calendar() {
        ContentValues v = new ContentValues();
        v.put("account_name", "Demo"); v.put("account_type", CalendarContract.ACCOUNT_TYPE_LOCAL); v.put("name", "Demo"); v.put("calendar_displayName", "Personal");
        v.put("calendar_color", 0xFF0050EF); v.put("calendar_access_level", 700); v.put("ownerAccount", "Demo"); v.put("visible", 1); v.put("sync_events", 1);
        Uri u = CalendarContract.Calendars.CONTENT_URI.buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter("account_name", "Demo").appendQueryParameter("account_type", CalendarContract.ACCOUNT_TYPE_LOCAL).build();
        long cal = ContentUris.parseId(getContentResolver().insert(u, v));
        event(cal, 0, 12, 0, 120, "Picnic at the lake", "Boathouse");
        event(cal, 0, 19, 30, 60, "Yoga", "Studio 4");
        event(cal, 1, 9, 40, 45, "Train to the coast", "Platform 3");
        event(cal, 2, 18, 0, 90, "Band practice", "Garage");
        event(cal, 5, 10, 0, 30, "Dentist", "Main street 12");
        event(cal, 8, 13, 0, 120, "Lunch with Ana", "Corner Cafe");
    }

    private void photos() throws Exception {
        String[] files = getAssets().list("photos"); Arrays.sort(files);
        for (String f : files) {
            String album = f.substring(3, f.length() - 4);
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_" + f.substring(0, 2) + ".jpg"); v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, album.equals("Camera") ? "DCIM/Camera" : "Pictures/" + album); v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(read(getAssets().open("photos/" + f))); }
            v.clear(); v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            getContentResolver().update(u, v, null, null);
        }
    }
}
