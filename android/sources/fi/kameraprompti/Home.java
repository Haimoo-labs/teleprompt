package fi.kameraprompti;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import fi.kameraprompti.Reader;

/* loaded from: classes.dex */
public final class Home extends Activity implements Reader.Control {
    static final String DEMO = "Aloitetaan päivän kahvista.\nEnsin jauhetaan pavut.\nSitten punnitaan kahvi.\nLopuksi kaadetaan kuuma vesi.";
    static final String KEY = "teksti";
    static final String PREF = "editori";
    String draft = "";
    EditText input;
    TextView note;
    boolean overlayRequestReturned;
    boolean pendingFloat;
    Reader reader;
    boolean resumed;
    boolean starting;
    boolean waitingOverlay;

    int dp(float f) {
        return Math.round(f * getResources().getDisplayMetrics().density);
    }

    TextView text(String str, int i, int i2) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        return textView;
    }

    GradientDrawable bg(int i, int i2) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(dp(i2));
        return gradientDrawable;
    }

    Button button(String str, boolean z, View.OnClickListener onClickListener) {
        Button button = new Button(this);
        button.setText(str);
        button.setAllCaps(false);
        button.setTextSize(16.0f);
        button.setTextColor(z ? -1 : -14729161);
        button.setBackground(bg(z ? -14331064 : -1905946, 11));
        button.setOnClickListener(onClickListener);
        return button;
    }

    void add(LinearLayout linearLayout, View view, int i, int i2) {
        if (i >= 0) {
            i = dp(i);
        }
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, i);
        layoutParams.topMargin = dp(i2);
        linearLayout.addView(view, layoutParams);
    }

    @Override // android.app.Activity
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        getWindow().addFlags(8192);
        getWindow().setStatusBarColor(-15326689);
        getWindow().setNavigationBarColor(-15326689);
        this.draft = getSharedPreferences(PREF, 0).getString(KEY, DEMO);
        if (bundle != null) {
            this.pendingFloat = bundle.getBoolean("pending");
            this.waitingOverlay = bundle.getBoolean("overlay");
            this.overlayRequestReturned = bundle.getBoolean("returned");
        }
        editor();
        if (getIntent().getBooleanExtra("stop", false)) {
            stopService(new Intent(this, (Class<?>) FloatReader.class));
        }
    }

    void editor() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(-723214);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(dp(20.0f), dp(22.0f), dp(20.0f), dp(24.0f));
        scrollView.addView(linearLayout);
        TextView textViewText = text("Kameraprompti", 29, -15390686);
        textViewText.setTypeface(Typeface.DEFAULT, 1);
        add(linearLayout, textViewText, -2, 0);
        add(linearLayout, text("Käsikirjoitus", 15, -14334663), -2, 16);
        this.input = new EditText(this);
        this.input.setTextSize(18.0f);
        this.input.setTextColor(-15456993);
        this.input.setGravity(8388659);
        this.input.setInputType(131073);
        this.input.setBackground(bg(-1, 12));
        this.input.setPadding(dp(14.0f), dp(12.0f), dp(14.0f), dp(12.0f));
        this.input.setText(this.draft);
        add(linearLayout, this.input, 200, 6);
        add(linearLayout, button("Käynnistä kelluva paneeli", true, new View.OnClickListener() { // from class: fi.kameraprompti.Home$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                this.f$0.m0lambda$0$fikamerapromptiHome(view);
            }
        }), 52, 16);
        add(linearLayout, button("Esikatsele tässä sovelluksessa", false, new View.OnClickListener() { // from class: fi.kameraprompti.Home$$ExternalSyntheticLambda3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                this.f$0.m1lambda$1$fikamerapromptiHome(view);
            }
        }), 52, 8);
        this.note = text("Kelluva paneeli seuraa mukana, kun avaat toisen sovelluksen. Puhe tunnistetaan tällä puhelimella.", 14, -11968939);
        add(linearLayout, this.note, -2, 14);
        linearLayout.setFocusableInTouchMode(true);
        linearLayout.requestFocus();
        setContentView(scrollView);
    }

    /* renamed from: lambda$0$fi-kameraprompti-Home, reason: not valid java name */
    /* synthetic */ void m0lambda$0$fikamerapromptiHome(View view) {
        ask(true);
    }

    /* renamed from: lambda$1$fi-kameraprompti-Home, reason: not valid java name */
    /* synthetic */ void m1lambda$1$fikamerapromptiHome(View view) {
        ask(false);
    }

    void save() {
        if (this.input != null) {
            this.draft = this.input.getText().toString();
            getSharedPreferences(PREF, 0).edit().putString(KEY, this.draft).apply();
        }
    }

    void ask(boolean z) {
        if (this.starting) {
            return;
        }
        save();
        if (this.draft.trim().isEmpty()) {
            this.input.setError("Liitä oma teksti ensin.");
            return;
        }
        this.pendingFloat = z;
        if (checkSelfPermission("android.permission.RECORD_AUDIO") != 0) {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 31);
            return;
        }
        if (z && !Settings.canDrawOverlays(this)) {
            this.waitingOverlay = true;
            this.overlayRequestReturned = false;
            this.note.setText("Valitse asetuksista Kameraprompti, salli näyttäminen muiden sovellusten päällä ja palaa takaisin.");
            try {
                startActivityForResult(new Intent("android.settings.action.MANAGE_OVERLAY_PERMISSION", Uri.parse("package:" + getPackageName())), 32);
                return;
            } catch (ActivityNotFoundException e) {
                this.waitingOverlay = false;
                this.note.setText("Salli asetuksista näyttäminen muiden sovellusten päällä.");
                return;
            }
        }
        launch(z);
    }

    @Override // android.app.Activity
    public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
        super.onRequestPermissionsResult(i, strArr, iArr);
        if (i == 31 && iArr.length > 0 && iArr[0] == 0) {
            ask(this.pendingFloat);
        } else if (i == 31) {
            this.note.setText("Puheenseuranta tarvitsee mikrofonin. Voit sallia sen sovelluksen asetuksista.");
        }
    }

    void launch(boolean z) {
        ((InputMethodManager) getSystemService("input_method")).hideSoftInputFromWindow(this.input.getWindowToken(), 0);
        if (z) {
            this.starting = true;
            this.note.setText("Avataan kelluva paneeli…");
            try {
                startForegroundService(new Intent(this, (Class<?>) FloatReader.class).setAction("fi.kameraprompti.START").putExtra("result", new ResultReceiver(new Handler(Looper.getMainLooper())) { // from class: fi.kameraprompti.Home.1
                    @Override // android.os.ResultReceiver
                    protected void onReceiveResult(int i, Bundle bundle) {
                        Home.this.starting = false;
                        if (Home.this.isFinishing() || Home.this.isDestroyed()) {
                            return;
                        }
                        if (i == 1) {
                            Home.this.note.setText("Kelluva paneeli on käytössä. Sulje se pyyhkäisemällä paneelia alas.");
                            if (Home.this.resumed) {
                                Home.this.moveTaskToBack(true);
                                return;
                            }
                            return;
                        }
                        Home.this.note.setText(bundle == null ? "Paneelin avaus epäonnistui." : bundle.getString("message"));
                    }
                }));
                return;
            } catch (RuntimeException e) {
                this.starting = false;
                this.note.setText("Paneelin käynnistys epäonnistui. " + e.getMessage());
                return;
            }
        }
        stopService(new Intent(this, (Class<?>) FloatReader.class));
        this.input = null;
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(dp(10.0f), dp(4.0f), dp(10.0f), dp(20.0f));
        linearLayout.setBackgroundColor(-1511701);
        this.reader = new Reader(this, this.draft, this);
        add(linearLayout, this.reader, 142, 0);
        this.note = text("Ladataan puhemallia…", 15, -14138568);
        add(linearLayout, this.note, -2, 24);
        add(linearLayout, text("Napauta paneelia tauottaaksesi. Pyyhkäise vasemmalle seuraavalle riville tai oikealle edelliselle.", 15, -12166831), -2, 12);
        add(linearLayout, button("Käynnistä kelluva paneeli", true, new View.OnClickListener() { // from class: fi.kameraprompti.Home$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                this.f$0.m2lambda$2$fikamerapromptiHome(view);
            }
        }), 50, 12);
        add(linearLayout, button("Takaisin käsikirjoitukseen", false, new View.OnClickListener() { // from class: fi.kameraprompti.Home$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                this.f$0.m3lambda$3$fikamerapromptiHome(view);
            }
        }), 50, 18);
        setContentView(linearLayout);
        getWindow().addFlags(128);
        this.reader.start();
    }

    /* renamed from: lambda$2$fi-kameraprompti-Home, reason: not valid java name */
    /* synthetic */ void m2lambda$2$fikamerapromptiHome(View view) {
        exit();
        ask(true);
    }

    /* renamed from: lambda$3$fi-kameraprompti-Home, reason: not valid java name */
    /* synthetic */ void m3lambda$3$fikamerapromptiHome(View view) {
        exit();
    }

    @Override // fi.kameraprompti.Reader.Control
    public void status(String str) {
        if (this.note != null) {
            this.note.setText(str);
        }
    }

    @Override // fi.kameraprompti.Reader.Control
    public void exit() {
        if (this.reader != null) {
            this.reader.end();
            this.reader = null;
        }
        getWindow().clearFlags(128);
        editor();
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i == 32) {
            this.overlayRequestReturned = true;
            continueAfterSettings();
        }
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        this.resumed = true;
        continueAfterSettings();
    }

    @Override // android.app.Activity
    protected void onPause() {
        this.resumed = false;
        super.onPause();
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z) {
            continueAfterSettings();
        }
    }

    void continueAfterSettings() {
        if (!this.waitingOverlay || !this.resumed || !this.overlayRequestReturned || !hasWindowFocus() || this.input == null) {
            return;
        }
        this.waitingOverlay = false;
        this.overlayRequestReturned = false;
        if (!Settings.canDrawOverlays(this)) {
            this.note.setText("Näyttölupa puuttuu. Paina Käynnistä kelluva paneeli, valitse Kameraprompti ja salli lupa.");
        } else {
            ask(true);
        }
    }

    @Override // android.app.Activity
    protected void onStop() {
        super.onStop();
        save();
        if (this.reader != null) {
            this.reader.pause();
        }
    }

    @Override // android.app.Activity
    protected void onDestroy() {
        if (this.reader != null) {
            this.reader.end();
        }
        super.onDestroy();
    }

    @Override // android.app.Activity
    protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        bundle.putBoolean("pending", this.pendingFloat);
        bundle.putBoolean("overlay", this.waitingOverlay);
        bundle.putBoolean("returned", this.overlayRequestReturned);
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        if (this.reader != null) {
            exit();
        } else {
            super.onBackPressed();
        }
    }
}
