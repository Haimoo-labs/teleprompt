using System;
using System.Diagnostics;

namespace Kameraprompti {
// A short history of microphone loudness. No audio or transcript is retained here.
internal sealed class VoiceTrace {
    public const int Bars = 9;
    readonly float[] history = new float[Bars + 1];
    readonly object gate = new object();
    readonly Func<double> time;
    public VoiceTrace() : this(() => Now) {}
    internal VoiceTrace(Func<double> time) { this.time = time; }
    int newest;
    double lastFrame = -1, frameDuration = 50;
    float envelope;

    public static double Now {
        get { return Stopwatch.GetTimestamp() * (1000.0 / Stopwatch.Frequency); }
    }
    public void Push(double rms, double milliseconds) {
        double db = 20 * Math.Log10(Math.Max(rms, 0.00001));
        double target = Math.Min(1, Math.Max(0, (db + 55) / 43));
        double duration = Math.Max(1, milliseconds);
        lock (gate) {
            double tau = target > envelope ? 28 : 76;
            envelope += (float)((target - envelope) * (1 - Math.Exp(-duration / tau)));
            if (envelope < 0.012f) envelope = 0;
            newest = (newest + 1) % history.Length;
            history[newest] = envelope;
            frameDuration = duration;
            lastFrame = time();
        }
    }
    public void Sample(double now, float[] destination) {
        lock (gate) {
            double age = Math.Max(0, now - lastFrame);
            double t = Math.Min(1, age / frameDuration);
            double fade = Math.Max(0, 1 - Math.Max(0, age - frameDuration * 2) / 180);
            for (int i = 0; i < Bars; i++) {
                int left = (newest + 1 + i) % history.Length;
                float previous = history[left], next = history[(left + 1) % history.Length];
                destination[i] = (float)((previous + (next - previous) * t) * fade);
            }
        }
    }
}
}
