package fi.kameraprompti;

import android.content.Context;
import android.content.res.AssetManager;
import android.media.AudioRecord;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayDeque;
import java.util.concurrent.Semaphore;

/* loaded from: classes.dex */
final class Voice {
    private static final Semaphore ENGINE = new Semaphore(1, true);
    final Context app;
    volatile boolean ended;
    int epoch;
    final Events events;
    int filled;
    boolean flushed;
    volatile boolean haltCapture;
    long lastSent;
    long lastVoice;
    AudioRecord recorder;
    long samples;
    int write;
    final Handler ui = new Handler(Looper.getMainLooper());
    final Object lock = new Object();
    final ArrayDeque<float[]> endings = new ArrayDeque<>();
    final short[] ring = new short[76800];
    boolean gap = true;

    interface Events {
        void level(float[] fArr, boolean z);

        void status(String str, boolean z);

        void text(String str, boolean z);
    }

    static native void close(long j);

    static native byte[] decode(long j, float[] fArr, int i);

    static native long open(AssetManager assetManager);

    Voice(Context context, Events events) {
        this.app = context.getApplicationContext();
        this.events = events;
    }

    /* renamed from: lambda$0$fi-kameraprompti-Voice, reason: not valid java name */
    /* synthetic */ void m4lambda$0$fikamerapromptiVoice(Runnable runnable) {
        if (this.ended) {
            return;
        }
        runnable.run();
    }

    void post(final Runnable runnable) {
        this.ui.post(new Runnable() { // from class: fi.kameraprompti.Voice$$ExternalSyntheticLambda3
            @Override // java.lang.Runnable
            public final void run() {
                this.f$0.m4lambda$0$fikamerapromptiVoice(runnable);
            }
        });
    }

    void start() {
        new Thread(new Runnable() { // from class: fi.kameraprompti.Voice$$ExternalSyntheticLambda4
            @Override // java.lang.Runnable
            public final void run() throws Throwable {
                this.f$0.run();
            }
        }, "fi-puhe").start();
    }

    void reset() {
        synchronized (this.lock) {
            this.epoch++;
            this.filled = 0;
            this.write = 0;
            this.lastVoice = 0L;
            this.lastSent = this.samples;
            this.gap = true;
            this.flushed = false;
            this.endings.clear();
        }
    }

    void stop() throws IllegalStateException {
        this.ended = true;
        synchronized (this.lock) {
            this.lock.notifyAll();
            if (this.recorder != null) {
                try {
                    this.recorder.stop();
                } catch (IllegalStateException e) {
                }
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: package-private */
    /* JADX WARN: Can't wrap try/catch for region: R(3:(3:142|5|(2:145|7)(2:8|(1:146)(1:(2:(20:148|(1:15)|16|17|(3:19|20|(3:22|(1:27)(1:26)|(2:29|30)))|31|32|(2:85|86)|152|34|35|(3:37|(1:39)(1:40)|41)|(1:43)(1:44)|45|(1:47)(1:48)|49|9f|78|79|151)(1:150)|149)(3:147|87|88))))|3|136) */
    /* JADX WARN: Code restructure failed: missing block: B:104:0x01b3, code lost:
    
        r0 = th;
     */
    /* JADX WARN: Code restructure failed: missing block: B:106:0x01b5, code lost:
    
        r0 = e;
     */
    /* renamed from: capture, reason: merged with bridge method [inline-methods] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public void m8lambda$5$fikamerapromptiVoice(android.media.AudioRecord r18) throws java.lang.Throwable {
        /*
            Method dump skipped, instructions count: 490
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: fi.kameraprompti.Voice.m8lambda$5$fikamerapromptiVoice(android.media.AudioRecord):void");
    }

    /* renamed from: lambda$2$fi-kameraprompti-Voice, reason: not valid java name */
    /* synthetic */ void m5lambda$2$fikamerapromptiVoice(boolean z) {
        this.events.status(z ? "Android mykisti mikrofonin. Tarkista toinen äänisovellus." : "Kuuntelee", false);
    }

    /* renamed from: lambda$3$fi-kameraprompti-Voice, reason: not valid java name */
    /* synthetic */ void m6lambda$3$fikamerapromptiVoice(float[] fArr, boolean z) {
        this.events.level(fArr, z);
    }

    /* renamed from: lambda$4$fi-kameraprompti-Voice, reason: not valid java name */
    /* synthetic */ void m7lambda$4$fikamerapromptiVoice(Exception exc) {
        this.events.status("Mikrofoni keskeytyi. " + exc.getMessage(), true);
    }

    float[] snapshot() {
        float[] fArr = new float[Math.max(this.filled, 16640)];
        int length = ((this.write - this.filled) + this.ring.length) % this.ring.length;
        int iMax = 0;
        for (int i = 0; i < this.filled; i++) {
            short s = this.ring[(length + i) % this.ring.length];
            iMax = Math.max(iMax, Math.abs((int) s));
            fArr[i] = s / 32768.0f;
        }
        if (iMax > 180 && iMax < 8192) {
            float fMin = Math.min(4.0f, 8192.0f / iMax);
            for (int i2 = 0; i2 < this.filled; i2++) {
                fArr[i2] = fArr[i2] * fMin;
            }
        }
        return fArr;
    }

    static boolean looping(String str) {
        Object[] objArr = Follow.tokens(str);
        for (int length = objArr.length; length >= Math.max(3, objArr.length - 1); length--) {
            for (int i = 1; i <= length / 3; i++) {
                int i2 = length;
                while (i2 > i && objArr[i2 - 1].equals(objArr[(i2 - i) - 1])) {
                    i2--;
                }
                int i3 = length - i2;
                if (i3 >= i * 2 && (i3 + i) * 2 >= objArr.length) {
                    return true;
                }
            }
        }
        return false;
    }

    /* JADX WARN: Removed duplicated region for block: B:160:0x01e9 A[Catch: all -> 0x0225, TRY_LEAVE, TryCatch #2 {all -> 0x0225, blocks: (B:158:0x01e5, B:160:0x01e9), top: B:213:0x01e5 }] */
    /* JADX WARN: Removed duplicated region for block: B:163:0x01f5  */
    /* JADX WARN: Removed duplicated region for block: B:181:0x021a  */
    /* JADX WARN: Removed duplicated region for block: B:189:0x022b  */
    /* JADX WARN: Removed duplicated region for block: B:207:0x0250  */
    /* JADX WARN: Removed duplicated region for block: B:209:0x0255  */
    /* JADX WARN: Removed duplicated region for block: B:256:? A[RETURN, SYNTHETIC] */
    /* JADX WARN: Removed duplicated region for block: B:257:? A[SYNTHETIC] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    void run() throws java.lang.Throwable {
        /*
            Method dump skipped, instructions count: 603
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: fi.kameraprompti.Voice.run():void");
    }

    /* renamed from: lambda$6$fi-kameraprompti-Voice, reason: not valid java name */
    /* synthetic */ void m9lambda$6$fikamerapromptiVoice() {
        this.events.status("Kuuntelee", false);
    }

    /* renamed from: lambda$7$fi-kameraprompti-Voice, reason: not valid java name */
    /* synthetic */ void m10lambda$7$fikamerapromptiVoice(int i, String str, boolean z) {
        synchronized (this.lock) {
            if (this.epoch != i) {
                return;
            }
            this.events.text(str, z);
        }
    }

    /* renamed from: lambda$8$fi-kameraprompti-Voice, reason: not valid java name */
    /* synthetic */ void m11lambda$8$fikamerapromptiVoice(Throwable th) {
        this.events.status("Kuuntelu ei käynnistynyt. " + th.getMessage(), true);
    }
}
