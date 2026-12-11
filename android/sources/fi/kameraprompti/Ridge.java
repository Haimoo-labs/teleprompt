package fi.kameraprompti;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

/* loaded from: classes.dex */
final class Ridge {
    LinearGradient gradient;
    int height;
    int width;
    static final float[] X = {0.0f, 0.09f, 0.2f, 0.255f, 0.34f, 0.405f, 0.435f, 0.49f, 0.54f, 0.62f, 0.675f, 0.715f, 0.79f, 0.89f, 1.0f};
    static final float[] Y = {0.92f, 0.87f, 0.87f, 0.84f, 0.68f, 0.665f, 0.65f, 0.505f, 0.515f, 0.6f, 0.68f, 0.785f, 0.776f, 0.848f, 0.935f};
    static final float[] PEAK = {0.175f, 0.255f, 0.338f, 0.407f, 0.462f, 0.544f, 0.616f, 0.707f, 0.781f, 0.855f};
    static final int[] COLORS = {-15151648, -11627777, -6191873, -756528, -26008, -11405};
    final Paint p = new Paint(1);
    final Path path = new Path();
    final Path curve = new Path();

    Ridge() {
    }

    static float height(float f) {
        float f2;
        int i = 0;
        while (i < X.length - 2) {
            int i2 = i + 1;
            if (X[i2] >= f) {
                break;
            }
            i = i2;
        }
        int i3 = i + 1;
        float fMax = Math.max(0.0f, Math.min(1.0f, (f - X[i]) / (X[i3] - X[i])));
        float f3 = X[i3] - X[i];
        float f4 = Y[i];
        float f5 = Y[i3];
        if (i == 0) {
            f2 = f5 - f4;
        } else {
            int i4 = i - 1;
            f2 = ((Y[i3] - Y[i4]) * f3) / (X[i3] - X[i4]);
        }
        int i5 = i + 2;
        float f6 = i5 >= X.length ? f5 - f4 : (f3 * (Y[i5] - Y[i])) / (X[i5] - X[i]);
        float f7 = 2.0f * fMax * fMax;
        float f8 = 3.0f * fMax * fMax;
        float f9 = (((f7 * fMax) - f8) + 1.0f) * f4;
        float f10 = fMax * fMax;
        float f11 = f10 * fMax;
        return f9 + (((f11 - f7) + fMax) * f2) + ((((-2.0f) * fMax * fMax * fMax) + f8) * f5) + ((f11 - f10) * f6);
    }

    void draw(Canvas canvas, int i, int i2, float[] fArr) {
        int i3 = i;
        float[] fArr2 = fArr;
        int i4 = 0;
        if (i3 != this.width || i2 != this.height) {
            this.width = i3;
            this.height = i2;
            float f = i3;
            this.gradient = new LinearGradient(0.0f, 0.0f, f, 0.0f, COLORS, (float[]) null, Shader.TileMode.CLAMP);
            this.curve.reset();
            int i5 = 0;
            while (i5 <= 150) {
                float f2 = i5 / 150.0f;
                float fHeight = height(f2) * i2;
                if (i5 == 0) {
                    this.curve.moveTo(0.0f, fHeight);
                } else {
                    this.curve.lineTo(f2 * f, fHeight);
                }
                i5++;
                i3 = i;
                fArr2 = fArr;
            }
        }
        canvas.drawColor(-15920608);
        this.p.setShader(this.gradient);
        this.p.setStyle(Paint.Style.STROKE);
        this.p.setStrokeJoin(Paint.Join.ROUND);
        this.p.setStrokeCap(Paint.Cap.ROUND);
        int i6 = 0;
        while (i6 < 3) {
            this.p.setStrokeWidth(i2 * (i6 == 0 ? 0.07f : i6 == 1 ? 0.03f : 0.009f));
            this.p.setAlpha(i6 == 0 ? 15 : i6 == 1 ? 47 : 203);
            canvas.drawPath(this.curve, this.p);
            i6++;
            i3 = i;
            fArr2 = fArr;
        }
        while (i4 < fArr2.length) {
            float f3 = fArr2[i4];
            if (f3 >= 0.015f) {
                float f4 = i3;
                float f5 = PEAK[i4] * f4;
                float f6 = i2;
                float fHeight2 = height(PEAK[i4]) * f6;
                float fSin = ((((float) Math.sin(((i4 + 0.5d) * 3.141592653589793d) / fArr2.length)) * 0.2f) + 0.1f) * f6 * f3;
                float f7 = (PEAK[i4] - 0.36f) * fSin * 0.93f;
                float f8 = f4 * ((f3 * 0.013f) + 0.013f);
                this.path.reset();
                float f9 = fHeight2 + 1.0f;
                this.path.moveTo(f5 - f8, f9);
                float f10 = f5 + f7;
                float f11 = fHeight2 - fSin;
                this.path.cubicTo(f5 - (0.25f * f8), fHeight2, f5 + (0.37f * f7), fHeight2 - (0.43f * fSin), f10, f11);
                this.path.cubicTo((0.86f * f7) + f5 + (0.22f * f8), fHeight2 - (0.82f * fSin), f5 + (0.27f * f8), fHeight2 - (0.09f * fSin), f5 + f8, f9);
                this.path.close();
                this.p.setStyle(Paint.Style.FILL);
                this.p.setAlpha((int) ((f3 * 92.0f) + 85.0f));
                canvas.drawPath(this.path, this.p);
                this.path.reset();
                this.path.moveTo(f5 - (f8 * 0.62f), fHeight2);
                this.path.quadTo(f5 + (f7 * 0.3f), fHeight2 - (fSin * 0.3f), f10, f11);
                this.p.setStyle(Paint.Style.STROKE);
                this.p.setStrokeWidth(Math.max(1.0f, f6 * 0.006f));
                this.p.setAlpha(228);
                canvas.drawPath(this.path, this.p);
            }
            i4++;
            i3 = i;
            fArr2 = fArr;
        }
        this.p.setShader(null);
        this.p.setStyle(Paint.Style.FILL);
        this.p.setAlpha(255);
    }
}
