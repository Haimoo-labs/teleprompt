package fi.kameraprompti;

/* loaded from: classes.dex */
final class Spectrum {
    static final int BANDS = 10;
    static final float[] CUT = {75.0f, 155.0f, 260.0f, 400.0f, 590.0f, 860.0f, 1270.0f, 1950.0f, 3100.0f, 4800.0f, 7400.0f};
    static final int N = 512;
    final double[] re = new double[N];
    final double[] im = new double[N];
    final double[] window = new double[N];
    final float[] levels = new float[BANDS];

    Spectrum() {
        for (int i = 0; i < N; i++) {
            this.window[i] = 0.5d - (Math.cos((i * 6.283185307179586d) / 511.0d) * 0.5d);
        }
    }

    void add(short[] sArr) {
        int i;
        int i2;
        int i3 = 0;
        while (true) {
            i = N;
            if (i3 >= N) {
                break;
            }
            this.re[i3] = (sArr[i3] / 32768.0d) * this.window[i3];
            this.im[i3] = 0.0d;
            i3++;
        }
        int i4 = 1;
        int i5 = 0;
        while (i4 < i) {
            int i6 = 256;
            while ((i5 & i6) != 0) {
                i5 ^= i6;
                i6 >>= 1;
            }
            i5 ^= i6;
            if (i4 < i5) {
                double d = this.re[i4];
                this.re[i4] = this.re[i5];
                this.re[i5] = d;
            }
            i4++;
            i = N;
        }
        for (int i7 = 2; i7 <= i; i7 *= 2) {
            double d2 = (-6.283185307179586d) / i7;
            double dCos = Math.cos(d2);
            double dSin = Math.sin(d2);
            for (int i8 = 0; i8 < i; i8 += i7) {
                double d3 = 0.0d;
                double d4 = 1.0d;
                int i9 = 0;
                while (true) {
                    int i10 = i7 / 2;
                    if (i9 >= i10) {
                        break;
                    }
                    int i11 = i8 + i9;
                    int i12 = i11 + i10;
                    double d5 = (this.re[i12] * d4) - (this.im[i12] * d3);
                    double d6 = (this.re[i12] * d3) + (this.im[i12] * d4);
                    this.re[i12] = this.re[i11] - d5;
                    this.im[i12] = this.im[i11] - d6;
                    double[] dArr = this.re;
                    dArr[i11] = dArr[i11] + d5;
                    double[] dArr2 = this.im;
                    dArr2[i11] = dArr2[i11] + d6;
                    double d7 = (d4 * dCos) - (d3 * dSin);
                    d3 = (d4 * dSin) + (d3 * dCos);
                    i9++;
                    d4 = d7;
                    i = N;
                }
            }
        }
        int i13 = 0;
        while (i13 < BANDS) {
            float f = 512.0f;
            int iCeil = (int) Math.ceil((CUT[i13] * 512.0f) / 16000.0d);
            double d8 = 0.0d;
            while (true) {
                i2 = i13 + 1;
                if (iCeil >= (CUT[i2] * f) / 16000.0d) {
                    break;
                }
                d8 += (this.re[iCeil] * this.re[iCeil]) + (this.im[iCeil] * this.im[iCeil]);
                iCeil++;
                f = 512.0f;
            }
            float fMax = (float) Math.max(0.0d, Math.min(1.0d, (((Math.log10(((d8 * 8.0d) / 262144.0d) + 1.0E-12d) * 10.0d) + 63.0d) + (i13 * 0.6d)) / 49.0d));
            float[] fArr = this.levels;
            fArr[i13] = fArr[i13] + ((fMax - this.levels[i13]) * (fMax > this.levels[i13] ? 0.65f : 0.24f));
            if (this.levels[i13] < 0.008f) {
                this.levels[i13] = 0.0f;
            }
            i13 = i2;
        }
    }
}
