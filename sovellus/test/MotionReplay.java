import fi.kameraprompti.core.*;
import java.nio.file.*;
import java.util.*;

/** Replay Bench recognition events against simulated display clocks. No camera or Android rendering. */
class MotionReplay {
    private static final PromptLayout layout = new PromptLayout(432, 72f);

    public static void main(String[] args) throws Exception {
        var cases = new LinkedHashMap<String,List<String[]>>();
        for (String line : Files.readAllLines(Path.of("results"))) {
            var fields = line.split(";", -1);
            cases.computeIfAbsent(fields[0], k -> new ArrayList<>()).add(fields);
        }
        for (var entry : cases.entrySet()) {
            var lines = Files.readAllLines(Path.of(entry.getKey()+".txt"));
            for (int hz : new int[]{60, 90, 120}) {
                replay(entry.getKey(), new Aligner(lines), entry.getValue(), hz);
            }
        }
    }

    static void replay(String name, Aligner reader, List<String[]> events, int hz) {
        var motion = new PromptMotion(layout.getPitch());
        int index = 0, hits = 0, changes = 0;
        double maxStep = 0, maxLag = 0, peak = 0;
        int stops = 0;
        long lastTarget = 0, lastMove = 0;
        long end = Math.round(Double.parseDouble(events.get(events.size()-1)[3])) + 2000;
        for (int frame = 0; ; frame++) {
            long now = Math.round(frame * 1000.0 / hz);
            if (now > end) break;
            while (index < events.size()) {
                var event = events.get(index);
                long t = Math.round(Double.parseDouble(event[3]));
                if (t > now) break;
                index++;
                if (event[7].isEmpty()) reader.resetPartial();
                else if (reader.hear(event[7], event[6].equals("p"))) {
                    hits++;
                    double target = layout.target(reader);
                    if (target > motion.getTarget()) lastTarget = t;
                    motion.aim(target, t);
                }
                if (!event[4].equals(event[5])) changes++;
                if (reader.getLine()+1 != Integer.parseInt(event[5])) throw new AssertionError(name);
            }
            double before = motion.getOffset();
            double previousSpeed = motion.getSpeed();
            if (motion.getMoving()) motion.frame(now);
            peak = Math.max(peak, motion.getSpeed() / layout.getPitch());
            if (peak > 2.100001) throw new AssertionError(name + " speed limit");
            if (motion.getSpeed() == 0 && previousSpeed > 0 &&
                    motion.getTarget() < (reader.getLines().size()-1)*layout.getPitch()) stops++;
            double step = (motion.getOffset() - before) / layout.getPitch();
            if (step < 0 || step > 2.1 / hz + 0.01 || motion.getOffset() > motion.getTarget())
                throw new AssertionError(name + " invalid step " + step);
            if (step > 0) lastMove = now;
            maxStep = Math.max(maxStep, step);
            maxLag = Math.max(maxLag, (motion.getTarget()-motion.getOffset()) / layout.getPitch());
        }
        if (motion.getMoving() || motion.getTarget() != motion.getOffset()) throw new AssertionError(name);
        System.out.printf(Locale.ROOT,"%s %d Hz, %d hits, %d changes, max step %.4f rows, max gap %.3f rows, settled %d ms after last target, peak %.3f rows/s, %d stops before end%n",
            name, hz, hits, changes, maxStep, maxLag, lastMove-lastTarget, peak, stops);
    }
}
