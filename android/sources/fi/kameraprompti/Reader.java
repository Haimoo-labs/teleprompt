package fi.kameraprompti;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import fi.kameraprompti.Voice;
import java.util.ArrayList;
import java.util.Arrays;

/* loaded from: classes.dex */
final class Reader extends View implements Voice.Events {
    static final int[] TINT = {-329225, -2827036, -4010536, -4602671};
    boolean canceled;
    final Control control;
    float downX;
    float downY;
    final float dp;
    final Typeface face;
    final VoiceField field;
    Follow follow;
    final float font;
    int from;
    String heard;
    final Paint ink;
    boolean jump;
    final float[] levels;
    final Path mask;
    boolean moving;
    final String script;
    long started;
    String status;
    int target;
    Voice voice;

    interface Control {
        void exit();

        void status(String str);
    }

    Reader(Context context, String str, Control control) {
        super(context);
        this.field = new VoiceField();
        this.ink = new Paint(129);
        this.mask = new Path();
        this.levels = new float[10];
        this.face = Typeface.create("sans-serif", 0);
        this.status = "";
        this.heard = "";
        this.script = str;
        this.control = control;
        this.dp = getResources().getDisplayMetrics().density;
        this.font = this.dp * 19.0f;
        this.ink.setTextSize(this.font);
        this.ink.setTypeface(this.face);
        setClickable(true);
        setFocusable(true);
        setContentDescription("Kameraprompti. Napauta taukoa tai jatka. Pyyhkäise vasemmalle seuraavalle riville.");
    }

    int panelHeight() {
        return Math.round(this.dp * 142.0f);
    }

    static int mix(int i, int i2, float f) {
        return Color.rgb((int) (Color.red(i) + ((Color.red(i2) - Color.red(i)) * f)), (int) (Color.green(i) + ((Color.green(i2) - Color.green(i)) * f)), (int) (Color.blue(i) + ((Color.blue(i2) - Color.blue(i)) * f)));
    }

    float row() {
        return this.dp * 29.0f;
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r3v2 */
    /* JADX WARN: Type inference failed for: r3v7 */
    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        int length;
        float f;
        int i5;
        Reader reader = this;
        super.onSizeChanged(i, i2, i3, i4);
        if (i <= 0 || i2 <= 0) {
            return;
        }
        reader.mask.reset();
        float f2 = i;
        reader.mask.addRoundRect(0.0f, 0.0f, f2, i2, reader.dp * 16.0f, reader.dp * 16.0f, Path.Direction.CW);
        int i6 = 0;
        int i7 = 1;
        if (reader.follow != null) {
            length = 0;
            for (int i8 = 0; i8 < reader.follow.line; i8++) {
                length += reader.follow.lines[i8].length() + 1;
            }
        } else {
            length = 0;
        }
        ArrayList arrayList = new ArrayList();
        reader.ink.setTextSize(reader.font);
        reader.ink.setTypeface(reader.face);
        String[] strArrSplit = reader.script.trim().split("(?:\\r?\\n)+|(?<=[.!?…])\\s+");
        int length2 = strArrSplit.length;
        int i9 = 0;
        while (i9 < length2) {
            String[] strArrSplit2 = strArrSplit[i9].trim().split("\\s+");
            int length3 = strArrSplit2.length;
            int i10 = i6;
            String str = "";
            boolean z = i6;
            while (i10 < length3) {
                String strSubstring = strArrSplit2[i10];
                if (strSubstring.isEmpty()) {
                    f = f2;
                    i5 = i7;
                } else {
                    String str2 = str.isEmpty() ? strSubstring : String.valueOf(str) + " " + strSubstring;
                    if (!str.isEmpty() && reader.ink.measureText(str2) > f2 - (reader.dp * 42.0f)) {
                        arrayList.add(str);
                        str = "";
                    }
                    while (true) {
                        if (reader.ink.measureText(strSubstring) <= f2 - (reader.dp * 42.0f)) {
                            f = f2;
                            i5 = 1;
                            break;
                        }
                        Paint paint = reader.ink;
                        float fMax = Math.max(1.0f, f2 - (reader.dp * 42.0f));
                        f = f2;
                        i5 = 1;
                        int iMax = Math.max(1, paint.breakText(strSubstring, true, fMax, null));
                        if (iMax >= strSubstring.length()) {
                            break;
                        }
                        arrayList.add(strSubstring.substring(0, iMax));
                        strSubstring = strSubstring.substring(iMax);
                        reader = this;
                        f2 = f;
                    }
                    str = str.isEmpty() ? strSubstring : String.valueOf(str) + " " + strSubstring;
                }
                i10++;
                reader = this;
                i7 = i5;
                z = false;
                f2 = f;
            }
            if (!str.isEmpty()) {
                arrayList.add(str);
            }
            i9++;
            i6 = z;
        }
        if (arrayList.isEmpty()) {
            arrayList.add("Kirjoita käsikirjoitus.");
        }
        reader.follow = new Follow((String[]) arrayList.toArray(new String[i6]));
        int length4 = i6;
        while (reader.follow.line + i7 < arrayList.size() && ((String) arrayList.get(reader.follow.line)).length() + length4 + i7 <= length) {
            Follow follow = reader.follow;
            int i11 = follow.line;
            follow.line = i11 + 1;
            length4 += ((String) arrayList.get(i11)).length() + i7;
        }
        int i12 = reader.follow.line;
        reader.from = i12;
        reader.target = i12;
        reader.moving = i6;
        invalidate();
    }

    void start() {
        if (this.canceled || this.voice != null) {
            return;
        }
        this.heard = "";
        status("Ladataan puhemallia…", false);
        this.voice = new Voice(getContext(), this);
        this.voice.start();
        invalidate();
    }

    void pause() {
        if (this.voice != null) {
            Voice voice = this.voice;
            this.voice = null;
            voice.stop();
        }
        Arrays.fill(this.levels, 0.0f);
        if (this.follow != null) {
            this.follow.clear();
        }
        status("Tauko · jatka napauttamalla", false);
    }

    void end() {
        this.canceled = true;
        if (this.voice != null) {
            this.voice.stop();
        }
        this.voice = null;
        Arrays.fill(this.levels, 0.0f);
    }

    @Override // android.view.View
    public boolean performClick() {
        super.performClick();
        if (this.voice == null) {
            start();
            return true;
        }
        pause();
        return true;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) throws IllegalStateException {
        if (motionEvent.getActionMasked() == 0) {
            this.downX = motionEvent.getX();
            this.downY = motionEvent.getY();
            return true;
        }
        if (motionEvent.getActionMasked() != 1) {
            return true;
        }
        float x = motionEvent.getX() - this.downX;
        float y = motionEvent.getY() - this.downY;
        if (Math.abs(x) > this.dp * 38.0f && Math.abs(x) > Math.abs(y)) {
            move(x < 0.0f ? 1 : -1);
        } else if (y > this.dp * 52.0f) {
            this.control.exit();
        } else if (Math.abs(y) < this.dp * 20.0f) {
            performClick();
        }
        return true;
    }

    void move(int i) throws IllegalStateException {
        if (this.follow == null) {
            return;
        }
        if (this.voice != null) {
            this.voice.reset();
        }
        this.follow.move(this.follow.line + i);
        updateLine();
    }

    void updateLine() throws IllegalStateException {
        if (this.follow != null && this.follow.line != this.target && !this.moving) {
            animateTo(this.follow.line);
        }
        if (this.follow != null && this.follow.finished && this.voice != null) {
            pause();
            status("Valmis", false);
        }
        invalidate();
    }

    void animateTo(int i) {
        this.from = this.target;
        this.target = i;
        this.started = SystemClock.uptimeMillis();
        this.moving = true;
        this.jump = Math.abs(this.target - this.from) > 1;
    }

    @Override // fi.kameraprompti.Voice.Events
    public void level(float[] fArr, boolean z) throws IllegalStateException {
        if (this.voice == null) {
            return;
        }
        System.arraycopy(fArr, 0, this.levels, 0, this.levels.length);
        if (z && this.follow != null && this.follow.quiet(SystemClock.uptimeMillis())) {
            updateLine();
        }
        invalidate();
    }

    @Override // fi.kameraprompti.Voice.Events
    public void text(String str, boolean z) throws IllegalStateException {
        if (this.voice == null) {
            return;
        }
        this.heard = str;
        if (this.follow != null && this.follow.hear(str, z, SystemClock.uptimeMillis())) {
            updateLine();
        }
        invalidate();
    }

    @Override // fi.kameraprompti.Voice.Events
    public void status(String str, boolean z) throws IllegalStateException {
        if (z && this.voice != null) {
            this.voice.stop();
            this.voice = null;
            Arrays.fill(this.levels, 0.0f);
        }
        this.status = str;
        this.control.status(str);
        invalidate();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float f;
        float f2;
        float f3;
        float fAbs;
        if (this.follow == null) {
            return;
        }
        int iSave = canvas.save();
        canvas.clipPath(this.mask);
        this.field.draw(canvas, getWidth(), getHeight(), this.levels);
        float f4 = this.target;
        float f5 = 3.0f;
        if (!this.moving) {
            f = f4;
            f2 = 1.0f;
        } else {
            float fMin = Math.min(1.0f, (SystemClock.uptimeMillis() - this.started) / (this.jump ? 180.0f : 190.0f));
            float f6 = fMin * 2.0f;
            float f7 = fMin * fMin * (3.0f - f6);
            if (this.jump) {
                f3 = fMin < 0.5f ? this.from : this.target;
                fAbs = Math.abs(f6 - 1.0f);
            } else {
                f3 = this.from + ((this.target - this.from) * f7);
                fAbs = 1.0f;
            }
            if (fMin >= 1.0f) {
                this.moving = false;
                if (this.follow.line != this.target) {
                    animateTo(this.follow.line);
                }
            }
            f = f3;
            f2 = fAbs;
        }
        float f8 = this.dp * 7.0f;
        this.ink.setColor(-6626088);
        canvas.drawRoundRect(this.dp * 9.0f, (this.dp * 8.0f) + f8, this.dp * 11.5f, (this.dp * 20.0f) + f8, this.dp * 2.0f, this.dp * 2.0f, this.ink);
        canvas.save();
        canvas.clipRect(this.dp * 16.0f, f8, getWidth() - (this.dp * 9.0f), f8 + (row() * 4.0f));
        this.ink.setTypeface(this.face);
        this.ink.setTextSize(this.font);
        int iMax = Math.max(0, (int) Math.floor(f));
        while (iMax < this.follow.lines.length && iMax <= ((int) f) + 4) {
            float f9 = iMax - f;
            float fMin2 = Math.min(f5, Math.abs(f9));
            int i = (int) fMin2;
            this.ink.setColor(mix(TINT[i], TINT[Math.min(3, i + 1)], fMin2 - i));
            this.ink.setAlpha((int) (255.0f * f2));
            this.ink.setShadowLayer(this.dp * 2.9f, 0.0f, 0.0f, -16512745);
            canvas.drawText(this.follow.lines[iMax], this.dp * 19.0f, (f8 + ((f9 + 0.5f) * row())) - ((this.ink.ascent() + this.ink.descent()) / 2.0f), this.ink);
            iMax++;
            f5 = 3.0f;
        }
        canvas.restore();
        this.ink.clearShadowLayer();
        this.ink.setAlpha(255);
        this.ink.setColor(-1907216);
        this.ink.setTextSize(this.dp * 10.0f);
        canvas.drawText(TextUtils.ellipsize((!this.status.equals("Kuuntelee") || this.heard.isEmpty()) ? this.status : "Kuultu · " + this.heard, new TextPaint(this.ink), getWidth() - (this.dp * 35.0f), TextUtils.TruncateAt.END).toString(), this.dp * 19.0f, getHeight() - (this.dp * 5.0f), this.ink);
        canvas.restoreToCount(iSave);
        if (this.moving) {
            postInvalidateOnAnimation();
        }
    }
}
