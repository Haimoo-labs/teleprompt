package fi.kameraprompti;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.SystemClock;
import java.util.Arrays;

/* loaded from: classes.dex */
final class VoiceField {
    private static final int H = 72;
    private static final int W = 192;
    private float air;
    private float bass;
    private float flow;
    private boolean idleRendered;
    private long last;
    private float mid;
    private final Bitmap image = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final int[] pixels = new int[13824];
    private final Rect bounds = new Rect();
    private final Paint paint = new Paint(6);
    private final float[] red = new float[H];
    private final float[] green = new float[H];
    private final float[] blue = new float[H];
    private final float[] falloff = new float[3073];
    private final float[] pool = new float[13824];
    private final float[] center = new float[W];

    VoiceField() {
        for (int i = 0; i < this.falloff.length; i++) {
            this.falloff[i] = (float) Math.exp((-i) / 256.0d);
        }
        for (int i2 = 0; i2 < W; i2++) {
            float f = (i2 + 0.5f) / 192.0f;
            this.center[i2] = (gauss((f - 0.53f) / 0.22f) * 0.25f) + 0.11f;
            float fSmooth = smooth(0.01f, 0.19f, f) * (1.0f - smooth(0.86f, 1.0f, f));
            for (int i3 = 0; i3 < H; i3++) {
                this.pool[(i3 * W) + i2] = gauss((y(i3) - this.center[i2]) / 0.31f) * fSmooth;
            }
        }
    }

    private float decay(float f) {
        return this.falloff[Math.min(3072, (int) (f * 256.0f))];
    }

    private float gauss(float f) {
        return decay(f * f);
    }

    private static float y(int i) {
        return 1.0f - ((i + 0.5f) / 72.0f);
    }

    private static float sin(float f) {
        return (float) Math.sin(f);
    }

    private static float cos(float f) {
        return (float) Math.cos(f);
    }

    private static float mix(float f, float f2, float f3) {
        return f + ((f2 - f) * f3);
    }

    private static float smooth(float f, float f2, float f3) {
        float fMax = Math.max(0.0f, Math.min(1.0f, (f3 - f) / (f2 - f)));
        return fMax * fMax * (3.0f - (fMax * 2.0f));
    }

    private static float peak(float[] fArr, int i, int i2) {
        float fMax = 0.0f;
        while (i < i2) {
            fMax = Math.max(fMax, fArr[i]);
            i++;
        }
        return fMax;
    }

    private static float follow(float f, float f2, float f3) {
        float fMix = mix(f, f2, 1.0f - ((float) Math.exp((-f3) / (f2 > f ? 0.046f : 0.118f))));
        if (fMix < 0.002f) {
            return 0.0f;
        }
        return fMix;
    }

    void draw(Canvas canvas, int i, int i2, float[] fArr) {
        long jUptimeMillis = SystemClock.uptimeMillis();
        float fMin = this.last == 0 ? 0.032f : Math.min(0.08f, (jUptimeMillis - this.last) / 1000.0f);
        this.last = jUptimeMillis;
        this.bass = follow(this.bass, peak(fArr, 0, 3), fMin);
        this.mid = follow(this.mid, peak(fArr, 3, 7), fMin);
        this.air = follow(this.air, peak(fArr, 7, 10), fMin);
        boolean z = (this.bass + this.mid) + this.air == 0.0f;
        if (!z || !this.idleRendered) {
            this.flow += fMin * 2.7f * ((this.bass * 0.52f) + (this.mid * 0.42f) + (this.air * 0.23f));
            render();
        }
        this.idleRendered = z;
        this.bounds.set(0, 0, i, i2);
        canvas.drawBitmap(this.image, (Rect) null, this.bounds, this.paint);
    }

    private void render() {
        float f = 0.47f;
        float f2 = 0.4f;
        float f3 = 1.0f;
        float fMin = (Math.min(1.0f, (this.bass * 0.47f) + (this.mid * 0.4f) + (this.air * 0.25f)) * 0.96f) + 0.19f;
        for (int i = 0; i < W; i++) {
            float f4 = 0.5f;
            float f5 = (i + 0.5f) / 192.0f;
            Arrays.fill(this.red, 0.0f);
            Arrays.fill(this.green, 0.0f);
            Arrays.fill(this.blue, 0.0f);
            int i2 = 0;
            while (i2 < 4) {
                float f6 = i2;
                float fSin = (sin((9.0f * f5) + (1.74f * f6) + (this.flow * 0.31f)) * 0.33f) + 1.03f;
                float fSin2 = sin(((((0.6f * f6) + 8.0f) * f5) - (this.flow * 0.73f)) + (0.81f * f6) + (this.mid * 0.48f));
                float fSin3 = sin((15.0f * f5) + (0.71f * f6) + (this.flow * 0.38f) + (this.air * 0.62f));
                float fSin4 = this.center[i] + (0.024f * f6) + (0.061f * fSin2) + (fSin3 * 0.038f) + (this.bass * 0.038f * sin((10.0f * f5) + (1.3f * f6))) + (this.mid * 0.047f * cos((12.0f * f5) - f6));
                float fCos = (cos((8.0f * f5) + f6 + (this.flow * f)) * f4) + f4;
                float f7 = (0.058f * fCos * fCos) + 0.038f + (this.bass * 0.018f);
                float f8 = (fSin2 * 0.064f) + f5 + (f6 * 0.029f);
                float fSmooth = smooth(0.29f, 0.55f, f8);
                float fSmooth2 = smooth(0.45f, 0.68f, f8);
                float fSmooth3 = smooth(0.67f, 0.87f, f8);
                float fMix = mix(mix(mix(0.035f, 0.24f, fSmooth), 0.7f, fSmooth2), f3, fSmooth3);
                char c = 0;
                float fMix2 = mix(mix(mix(0.83f, 0.36f, fSmooth), 0.25f, fSmooth2), 0.28f, fSmooth3);
                float f9 = 0.47f;
                float fMix3 = mix(mix(0.84f, f3, fSmooth), 0.47f, fSmooth3);
                int i3 = 0;
                while (i3 < H) {
                    float fY = (y(i3) - fSin4) / f7;
                    if (Math.abs(fY) <= 3.4f) {
                        float fCos2 = ((((((cos((fY * 24.0f) + (3.0f * fSin3)) * 0.5f) + 0.5f) * ((this.air * 0.035f) + 0.034f)) + 0.31f) * decay(0.77f * fY * fY)) + (gauss(((fY + 0.62f) + (fSin3 * 0.19f)) / 0.26f) * 0.35f)) * fSin;
                        float[] fArr = this.red;
                        fArr[i3] = fArr[i3] + (fMix * fCos2);
                        float[] fArr2 = this.green;
                        fArr2[i3] = fArr2[i3] + (fMix2 * fCos2);
                        float[] fArr3 = this.blue;
                        fArr3[i3] = fArr3[i3] + (fCos2 * fMix3);
                    }
                    i3++;
                    f9 = 0.47f;
                    c = 0;
                }
                i2++;
                f = f9;
                f3 = 1.0f;
                f2 = 0.4f;
                f4 = 0.5f;
            }
            int i4 = 0;
            while (i4 < H) {
                int i5 = (i4 * W) + i;
                float f10 = this.pool[i5] * fMin;
                float fY2 = (f3 - y(i4)) * 0.016f;
                this.pixels[i5] = (((int) ((((fY2 * f2) + 0.022f) + ((f3 - decay(this.red[i4] * f10)) * 0.88f)) * 255.0f)) << 16) | (-16777216) | (((int) ((((fY2 * 0.48f) + 0.036f) + ((f3 - decay(this.green[i4] * f10)) * 0.88f)) * 255.0f)) << 8) | ((int) (((fY2 * 0.8f) + 0.066f + ((f3 - decay(this.blue[i4] * f10)) * 0.88f)) * 255.0f));
                i4++;
                f2 = 0.4f;
            }
        }
        this.image.setPixels(this.pixels, 0, W, 0, 0, W, H);
    }
}
