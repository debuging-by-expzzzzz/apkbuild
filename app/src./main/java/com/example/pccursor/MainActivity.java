package com.example.pccursor;

import android.app.Activity;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.*;
import android.os.*;
import android.widget.*;
import java.io.*;
import org.xmlpull.v1.XmlPullParser;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";
    private static final String[] POINTERS = {"pointer_arrow", "pointer_arrow_large"};
    private ICursorService service;
    private TextView log;

    private final ServiceConnection connection = new ServiceConnection() {
        public void onServiceConnected(ComponentName n, IBinder b) {
            service = ICursorService.Stub.asInterface(b);
            say("Служба подключена, uid Shizuku: " + Shizuku.getUid() + " (0 = root, 2000 = adb)");
        }
        public void onServiceDisconnected(ComponentName n) { service = null; }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setPadding(40, 40, 40, 40);
        button(root, "Подключить Shizuku", this::connect);
        button(root, "Поставить курсор ПК", this::apply);
        button(root, "Вернуть стандартный", this::reset);
        log = new TextView(this);
        log.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(log);
        root.addView(scroll);
        setContentView(root);
    }

    private void button(LinearLayout root, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> {
            try { action.run(); } catch (Exception e) { say("Ошибка: " + e); }
        });
        root.addView(b);
    }

    private void say(String s) { log.append(s + "\n"); }

    private void connect() {
        if (!Shizuku.pingBinder()) { say("Shizuku не запущен"); return; }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(1);
            say("Разрешите доступ и нажмите кнопку ещё раз");
            return;
        }
        Shizuku.bindUserService(new Shizuku.UserServiceArgs(
                new ComponentName(this, CursorService.class))
                .daemon(false).processNameSuffix("cursor").version(1), connection);
    }

    private void apply() {
        if (service == null) { say("Сначала подключите Shizuku"); return; }
        Resources sys = Resources.getSystem();
        int dpi = getResources().getDisplayMetrics().densityDpi;
        for (String pointer : POINTERS) {
            try {
                int id = sys.getIdentifier(pointer + "_icon", "drawable", "android");
                if (id == 0) { say(pointer + ": нет в системе"); continue; }
                XmlResourceParser x = sys.getXml(id);
                int type;
                do { type = x.next(); }
                while (type != XmlPullParser.START_TAG && type != XmlPullParser.END_DOCUMENT);
                int bitmap = x.getAttributeResourceValue(ANDROID, "bitmap", 0);
                float hx = dp(x.getAttributeValue(ANDROID, "hotSpotX"));
                float hy = dp(x.getAttributeValue(ANDROID, "hotSpotY"));
                x.close();
                if (bitmap == 0) { say(pointer + ": неизвестный формат"); continue; }
                File file = draw(pointer, hx, hy, pointer.endsWith("large") ? 2f : 1f);
                try (ParcelFileDescriptor fd = ParcelFileDescriptor.open(file,
                        ParcelFileDescriptor.MODE_READ_ONLY)) {
                    String res = sys.getResourceName(bitmap);
                    say(res + " → " + service.apply("pccursor_" + pointer, res, fd, dpi + "dpi"));
                }
            } catch (Exception e) {
                say(pointer + ": " + e);
            }
        }
        say("Если курсор не изменился, переподключите мышь.");
    }

    /** Hotspot is stored like "5.0dip"; returns pixels. */
    private float dp(String v) {
        if (v == null) return 0;
        return Float.parseFloat(v.replaceAll("[a-z]+$", ""))
                * getResources().getDisplayMetrics().density;
    }

    /** Classic white arrow with a black outline; the tip sits on the hotspot. */
    private File draw(String name, float hx, float hy, float size) throws IOException {
        float u = getResources().getDisplayMetrics().density * size; // 12 x 19 grid
        Bitmap bmp = Bitmap.createBitmap((int) (hx + 13 * u), (int) (hy + 20 * u),
                Bitmap.Config.ARGB_8888);
        float[][] pts = {{0,0},{0,17},{4,13},{7,19},{10,18},{7,12},{12,12}};
        Path path = new Path();
        path.moveTo(hx, hy);
        for (int i = 1; i < pts.length; i++) path.lineTo(hx + pts[i][0] * u, hy + pts[i][1] * u);
        path.close();
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u);
        p.setColor(Color.BLACK);
        c.drawPath(path, p);
        File file = new File(getCacheDir(), name + ".png");
        try (OutputStream out = new FileOutputStream(file)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        return file;
    }

    private void reset() {
        if (service == null) { say("Сначала подключите Shizuku"); return; }
        for (String pointer : POINTERS) {
            try { say(service.disable("pccursor_" + pointer)); }
            catch (RemoteException e) { say("Ошибка: " + e); }
        }
    }
}
