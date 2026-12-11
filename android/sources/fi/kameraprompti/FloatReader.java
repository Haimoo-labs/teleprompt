package fi.kameraprompti;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.Icon;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.ResultReceiver;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import fi.kameraprompti.Reader;

/* loaded from: classes.dex */
public final class FloatReader extends Service implements Reader.Control {
    static final String PAUSE = "fi.kameraprompti.PAUSE";
    static final String START = "fi.kameraprompti.START";
    static final String STOP = "fi.kameraprompti.STOP";
    static final int VISIBLE = 1;
    WindowManager.LayoutParams lp;
    Reader reader;
    Context windowContext;
    WindowManager wm;
    final String channel = "lukeminen";
    String state = "Valmistellaan";

    @Override // android.app.Service
    public void onCreate() {
        super.onCreate();
        this.windowContext = this;
        if (Build.VERSION.SDK_INT >= 30) {
            this.windowContext = createDisplayContext(((DisplayManager) getSystemService(DisplayManager.class)).getDisplay(0)).createWindowContext(2038, null);
        }
        this.wm = (WindowManager) this.windowContext.getSystemService("window");
        ((NotificationManager) getSystemService(NotificationManager.class)).createNotificationChannel(new NotificationChannel("lukeminen", "Kelluva lukupaneeli", 2));
    }

    PendingIntent action(String str, int i) {
        return PendingIntent.getService(this, i, new Intent(this, (Class<?>) FloatReader.class).setAction(str), 201326592);
    }

    Notification notification() {
        return new Notification.Builder(this, "lukeminen").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Kameraprompti").setContentText(this.state).setOngoing(true).setContentIntent(PendingIntent.getActivity(this, 3, new Intent(this, (Class<?>) Home.class).putExtra("stop", true).addFlags(67108864), 201326592)).addAction(new Notification.Action.Builder((Icon) null, "Tauko / jatko", action(PAUSE, VISIBLE)).build()).addAction(new Notification.Action.Builder((Icon) null, "Sulje", action(STOP, 2)).build()).build();
    }

    @Override // android.app.Service
    public int onStartCommand(Intent intent, int i, int i2) {
        String action = intent == null ? "" : intent.getAction();
        if (STOP.equals(action)) {
            stopSelf();
            return 2;
        }
        if (PAUSE.equals(action) && this.reader != null) {
            this.reader.performClick();
            return 2;
        }
        if (!START.equals(action)) {
            stopSelf();
            return 2;
        }
        final ResultReceiver resultReceiver = (ResultReceiver) intent.getParcelableExtra("result");
        try {
            startForeground(7319, notification());
        } catch (RuntimeException e) {
            String str = "Paneelia ei voitu avata. " + e.getMessage();
            if (resultReceiver != null) {
                Bundle bundle = new Bundle();
                bundle.putString("message", str);
                resultReceiver.send(0, bundle);
            }
            Log.e("Kameraprompti", "Overlay startup failed", e);
            stopSelf();
        }
        if (!Settings.canDrawOverlays(this)) {
            throw new SecurityException("Salli Kamerapromptin näyttäminen muiden sovellusten päällä.");
        }
        if (this.reader != null) {
            this.reader.end();
            this.wm.removeView(this.reader);
        }
        this.reader = new Reader(this.windowContext, getSharedPreferences("editori", 0).getString("teksti", "Aloitetaan päivän kahvista.\nEnsin jauhetaan pavut.\nSitten punnitaan kahvi.\nLopuksi kaadetaan kuuma vesi."), this);
        this.lp = new WindowManager.LayoutParams(width(), this.reader.panelHeight(), 2038, 16785448, -3);
        this.lp.gravity = 49;
        this.lp.y = Math.round(getResources().getDisplayMetrics().density * 4.0f);
        this.lp.setTitle("Kameraprompti • lukupaneeli");
        final Reader reader = this.reader;
        reader.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() { // from class: fi.kameraprompti.FloatReader.1
            @Override // android.view.ViewTreeObserver.OnPreDrawListener
            public boolean onPreDraw() {
                reader.getViewTreeObserver().removeOnPreDrawListener(this);
                if (resultReceiver != null) {
                    resultReceiver.send(FloatReader.VISIBLE, null);
                }
                return true;
            }
        });
        this.wm.addView(reader, this.lp);
        reader.start();
        return 2;
    }

    int width() {
        DisplayMetrics displayMetrics = this.windowContext.getResources().getDisplayMetrics();
        return (int) Math.min(displayMetrics.widthPixels - (displayMetrics.density * 12.0f), displayMetrics.density * 540.0f);
    }

    @Override // android.app.Service, android.content.ComponentCallbacks
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (this.reader == null || !this.reader.isAttachedToWindow()) {
            return;
        }
        this.lp.width = width();
        this.wm.updateViewLayout(this.reader, this.lp);
    }

    @Override // fi.kameraprompti.Reader.Control
    public void status(String str) {
        this.state = str;
        ((NotificationManager) getSystemService(NotificationManager.class)).notify(7319, notification());
    }

    @Override // fi.kameraprompti.Reader.Control
    public void exit() {
        stopSelf();
    }

    @Override // android.app.Service
    public void onDestroy() {
        if (this.reader != null) {
            this.reader.end();
            if (this.reader.isAttachedToWindow()) {
                this.wm.removeView(this.reader);
            }
            this.reader = null;
        }
        stopForeground(VISIBLE);
        super.onDestroy();
    }

    @Override // android.app.Service
    public IBinder onBind(Intent intent) {
        return null;
    }
}
