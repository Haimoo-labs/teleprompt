using System;

namespace Kameraprompti {
internal sealed class ReadingMotion {
    internal const int RowMilliseconds = 300;
    internal const int JumpMilliseconds = 220;
    int from, to, requested;
    long started;
    bool initialized;
    public bool Running { get; private set; }
    public double Position { get; private set; }
    public double Opacity { get; private set; }

    public void Request(int line, long now) {
        if (!initialized) {
            initialized = true;
            requested = to = line;
            Position = line;
            Opacity = 1;
            return;
        }
        requested = line;
        Advance(now);
    }
    public void Advance(long now) {
        if (Running) {
            bool jump = Math.Abs(to - from) > 1;
            double t = Math.Min(1, Math.Max(0, (now - started) /
                (double)(jump ? JumpMilliseconds : RowMilliseconds)));
            // Bounded easing, with zero velocity at both ends.
            double eased = t * t * (3 - 2 * t);
            if (jump) {
                Position = t < 0.5 ? from : to;
                double a = Math.Abs(2 * t - 1);
                Opacity = a * a * (3 - 2 * a);
            } else {
                Position = from + (to - from) * eased;
                Opacity = 1;
            }
            if (t < 1) return;
            Running = false;
        }
        // Coalesce new recognition results while a transition is in flight.
        if (to != requested) {
            from = to;
            to = requested;
            started = now;
            Running = true;
        }
    }
}
}
