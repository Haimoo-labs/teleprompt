import fi.kameraprompti.core.PromptMotion;
import java.util.Locale;

class TakeReplay {
    public static void main(String[] args) {
        for (int pitch : new int[]{72, 90, 120}) for (int hz : new int[]{60, 90, 120}) {
            replay(args[0], "A", pitch, hz, new int[]{1493,2022,3013,3517,5331,5589,7122},
                new double[]{21.6,32.4,54,159,174,189,234}, 3);
            replay(args[0], "B", pitch, hz, new int[]{2365,2628,3142,3474,3828,5277,5794},
                new double[]{21.6,32.4,43.2,54,159,174,189}, 4);
        }
    }

    static void replay(String version, String take, int pitch, int hz, int[] times, double[] targets, int jump) {
        var m = new PromptMotion(pitch);
        int hit = 0, stops = 0;
        long catchup = -1, last = 0;
        double peak = 0, acceleration = 0, gap = 0;
        for (int frame = 1; frame <= 14*hz; frame++) {
            long now = Math.round(frame * 1000.0 / hz);
            if (hit < times.length && now >= times[hit]) {
                m.aim(targets[hit] * pitch / 90, times[hit]);
                gap = Math.max(gap, m.getTarget() - m.getOffset());
                hit++;
            }
            double before = m.getOffset(), speed = m.getSpeed();
            m.frame(now);
            if (m.getOffset() < before || m.getOffset() > m.getTarget()) throw new AssertionError();
            if (hit < times.length && speed > 0 && !m.getMoving()) stops++;
            if (catchup < 0 && m.getOffset() >= (159.0/90 - .2) * pitch) catchup = now - times[jump];
            peak = Math.max(peak, m.getSpeed());
            acceleration = Math.max(acceleration, (m.getSpeed() - speed) * 1000 / (now - last));
            last = now;
        }
        if (catchup < 0 || m.getMoving()) throw new AssertionError();
        if (version.equals("1.5.0") && (peak > 1.65*pitch || acceleration > 3.2*pitch || catchup > 1100 || stops > 0)) throw new AssertionError();
        System.out.printf(Locale.ROOT,"%s,%s,%d,%d,%.2f,%.2f,%.2f,%d,%d%n",
            version,take,pitch,hz,peak,acceleration,gap,catchup,stops);
    }
}
