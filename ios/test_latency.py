import unittest
from latency import summarize


class Delays(unittest.TestCase):
    def test_external_reference_and_separate_takes(self):
        def row(t, event, take="a"):
            return dict(uptime_ms=t, otto=take, sana="2", kieli="fi-FI", kuvaus="true", tapahtuma=event)
        rows = [row(100, "osuma"), row(115, "liike"), row(130, "pysähdys", "b"), row(900, "pysähdys")]
        stats = {r[2]: r[3:] for r in summarize(rows, {("a","2"): 50})}
        self.assertEqual(stats["sanan_loppu_osuma"], (1, 50, 50, 50))
        self.assertEqual(stats["osuma_liike"], (1, 15, 15, 15))
        self.assertEqual(stats["liike_pysähdys"], (1, 785, 785, 785))
        self.assertNotIn("sanan_loppu_osuma", {r[2] for r in summarize(rows, {})})
