import unittest
from inspect_log import inspect


class EventOrder(unittest.TestCase):
    def test_timeout_and_stall(self):
        def row(kind, ms, finished=""):
            return dict(tyyppi=kind, istunto="1000", unix_ms=str(1000 + ms), kierros="2-5",
                        tunnistus_valmis_ms=finished, tila="tallennus", uusi_rivi="2")

        a = row("Tunnistus alkaa", 50)
        b = row("aikakatkaisu", 650)
        c = row("hylätty", 750, "250")
        stall = row("jumiutuminen", 3100)
        events = list(inspect([a, b, c, stall]))
        self.assertEqual(events[0][3], "työ valmis ennen hälytystä")
        self.assertEqual(events[1][4]["hylätty"], 1)
        self.assertEqual(next(inspect([a, c, b]))[3], "tulos kirjattiin ensin")
        self.assertEqual(next(inspect([a, b]))[3], "ei tulosta")
