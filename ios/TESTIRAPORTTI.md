# Kameraprompti iPhonelle · 1.0.0 (1)

[Toimeksianto #9](https://github.com/Haimoo-labs/teleprompt/issues/9) · [Lähdekoodi](https://github.com/Haimoo-labs/teleprompt/tree/feat/kameraprompti-ios/ios) · [Asennus ja käyttö](README.md)

Työhaara `feat/kameraprompti-ios` perustuu päähaaran versioon `4f28cb2`. Androidin [versio 1.5.0](https://github.com/Haimoo-labs/teleprompt/tree/1be2962c2d2da1ec4b56f5d734858f963a0252c3/sovellus) on vertailuaineisto. Muut alustat säilyvät ennallaan.

## Mitä on voitu todentaa

- **A · Ympäristö.** [Ensimmäinen koonti ja käynnistystesti](https://github.com/Haimoo-labs/teleprompt/actions/runs/49603677930) varmisti projektin luonnin ja jaetun schemen. iOS 17 on koonnin alaraja. Sovellus käyttää mm. iOS 17:n kameran kiertokulmaa. Uusi puherajapinta on rajattu iOS 26:een ja Swift 6.2:een. Omistajan puhelinmalli ja käyttöjärjestelmä ovat avoimia.
- **B · Kuvauspolku.** Yksi AVFoundation-istunto toimittaa saman ääninäytteen kirjoitukseen ja rajattuun tunnistusjonoon. Vain tunnistuksen kopio muunnetaan mallin muotoon. MOV saa kameran kuvan ja mikrofonin alkuperäisten aikaleimojen mukaisen AAC-äänen. Näkymäkerroksia ei viedä kirjoittimelle. Esikatselu peilaa etukameran, tiedosto ei. Tavoite on 1080p ja 30 kuvaa/s laitetuen mukaan.
- **C · Swift-ydin.** Linux, Swift 6.0.3. Kymmenen XCTest-testiä ja viivelaskennan Python-testi läpäisty. Toistokokeet alla.
- **D · Kuvaajan työnkulku.** Katso erilliset näkymä- ja tiedostokokeet alla.
- **E · Laite ja toimitus.** Fyysisiä iPhoneja 0. Allekirjoitusta varten ei ole määritetty kehittäjätiimiä, varmennetta eikä laiteprofiilia. Jakelukelpoista IPA-tiedostoa ei ole. TestFlightia tai App Storea ei ole käytetty. [Asennusohje](README.md) kattaa myös oman tiimin valinnan.

### Xcode ja simulaattori

[Ensimmäinen koko sovelluksen ajo](https://github.com/Haimoo-labs/teleprompt/actions/runs/49608553765) käytti macOS 15.8.3:a, Xcode 26.3:a, Swift 6.2.4:ää ja iPhone 16 Pro Max -simulaattoria (iOS 26.2). Allekirjoittamaton arm64-koonti ja neljä sovellustestiä onnistuivat. Aiemmilla koontikierroksilla korjattiin luonnoskirjaston vertailu ja virhemuuttujan nimi.

Mediatesti epäonnistui ensin. Yksi normaaliksi tarkoitettu otto sai osittaisen oton varoituksen myös uudelleen avattaessa. Tiedoston kesto ja molemmat raidat läpäisivät tarkistukset. Alkuperäinen testi ei kirjannut tarkkaa hylkäyssyytä. Koodissa havaittiin, että kirjoittimen ollessa hetkellisesti varattu näyte hylättiin heti. Nyt kumpikin raita käyttää omaa rajattua jonoa (6 kuvaa ja 40 äänipuskuria). Loppu tyhjennetään kirjoitussäikeellä enintään 600 millisekunnissa. Todellisesta menetyksestä varoitetaan edelleen. Keskeneräinen tiedosto säilyttää keskeytysmerkinnän myös historiassa.

[Korjatun version ajossa](https://github.com/Haimoo-labs/teleprompt/actions/runs/49612614613) lähde oli [dcf7e0d](https://github.com/Haimoo-labs/teleprompt/tree/dcf7e0d/ios). macOS 15.8.3, Xcode 26.3, XcodeGen 2.49.0, Swift 6.2.4 ja iPhone SE (3. sukupolvi), simulaattori iOS 18.6. Käytettävissä olleet simulaattoriversiot olivat 18.5, 18.6, 26.0, 26.1 ja 26.2. Versiota 17 ei ajettu.

| Tarkistus | Tulos |
|---|---|
| Swift-paketti ja viivelaskenta | 10/10 XCTest, 1/1 Python |
| iOS-koonti Xcodella | Onnistui ilman jakeluallekirjoitusta |
| Simulaattori | 5/5 XCTest, 15/15 kuvaa |
| Fyysinen iPhone | Ei ajettu |
| Allekirjoitettu jakelu | Ei tehty |

[DeviceTests](Tests/DeviceTests.swift) kokeili alkutilan, vanhan tuloksen hylkäyksen tekstitauon jälkeen, lokin esikatselun ja poiston sekä näkymien piirtämisen. [MediaTests](Tests/MediaTests.swift) käytti kolmea perättäistä 1,2 sekunnin ottoa. Jokaisessa kirjoitin hyväksyi kaikki 36 synteettistä kuvaa (360 × 640, 30 fps) ja 36 äänipuskuria (48 kHz, mono, siniääni). Testi tarkisti signaalitason, 16 kHz:n tunnistuskopion, tiedoston ja kummankin raidan keston 0,1 sekunnin tarkkuudella sekä varoituksen myös uudelleen avattaessa. Vain keskimmäisen oton viimeistelylle annettiin keskeytyslippu. Todellista puhelua ei simuloitu. Uusinta käytti eri simulaattoria kuin ensimmäinen ajo. Se ei yksin osoita alkuperäisen oireen poistuneen jokaisessa ympäristössä.

Simulaattori ilmoitti näkymien luonnin yhteydessä kahdesti puuttuvasta tiedostosta ilman tiedostonimeä. Kuvien kirjoitus ja kaikki tarkistukset onnistuivat. Xcoden AppIntents-metatietovaroitus koski sovelluksesta puuttuvaa valinnaista kehystä.

### Simulaattorikuvat

Kuvat on piirretty sovelluksen omista SwiftUI-näkymistä synteettisellä tekstillä. Musta tausta korvaa kameran. Ajastin, mittaritaso ja tulos ovat testitiloja. Näkymäkuvat eivät osoita, että kamera, mikrofoni tai katselu toimii. Alla on 390 × 844 pisteen näkymä. [Kaikki 15 kuvaa](Results/Simulaattori) sisältävät lisäksi 375 × 667 pisteen koon xxLarge-tekstillä sekä 844 × 390 pisteen vaaka-asettelun. Kyseessä ovat yhden simulaattorin näkymäkehykset.

| Editori | Harjoittelu | Kuvaus | Tekstitauko | Tulos |
|---|---|---|---|---|
| ![Editori](Results/Simulaattori/390-editori.png) | ![Harjoittelu](Results/Simulaattori/390-harjoittelu.png) | ![Kuvaus](Results/Simulaattori/390-kuvaus.png) | ![Tauko](Results/Simulaattori/390-tauko.png) | ![Tulos](Results/Simulaattori/390-tulos.png) |

Tarkistin kuvat silmämääräisesti. Pystynäkymässä lukumerkki ja neljä riviä pysyvät ylhäällä. Lopetussäädin säilyy samalla paikalla tekstitauolla. Pienen editorin harjoittelupainike näkyi SE-kokeessa. iOS 26.2:n pienessä näkymäkehyksessä se vaati vieritystä. Järjestelmän liittämispainikkeessa näkyy englanninkielisen simulaattorin teksti Paste. Vaakanäkymässä säätimet ovat sivulla. Testi käytti suurennettua säädintekstiä pienessä koossa. VoiceOverin lukujärjestys, todelliset turva-alueet ja auringonvalossa erottuminen vaativat laitetestin.

## Vertailu Androidiin

[A ja B Androidilla](Results/android.csv) · [Swift](Results/swift.csv) · [Nopeat vaihdot](Results/fast.csv) · [Testin lähde](Core/Tests/PromptCoreTests/ReadingTests.swift)

A ja B käyttävät samoja seitsemää aikaleimattua tavoitetta kuin TakeReplay.java. Ajopituus 14 s, näyttökello pyöristetty lähimpään millisekuntiin, rivivälit 72, 90 ja 120, taajuudet 60, 90 ja 120 Hz. Suurin ero otetaan uuden tavoitteen saapuessa ennen piirtoaskelta. Kiihtyvyys on suurin positiivinen nopeusmuutos sekunnissa. Pysähdys tarkoittaa liikkeen päättymistä ennen viimeistä tavoitetta. Kiinniotto päättyy, kun erotus hyppytavoitteeseen on enintään 0,2 riviä. Etäisyyksien yksikkö on sama laskennallinen ruutuyksikkö molemmissa ajoissa. Puhelimessa käytetään pisteitä.

| Syöte, riviväli 90 ja 60 Hz | Moottori | Huippu /s | Kiihtyvyys /s² | Suurin ero | Kiinniotto | Pysähdykset | Ylitykset tai paluut |
|---|---|---:|---:|---:|---:|---:|---:|
| A | Android ja Swift | 128,53 | 274,37 | 111,67 | 966 ms | 0 | 0 |
| B | Android ja Swift | 135,05 | 278,94 | 110,59 | 939 ms | 0 | 0 |
| Kuusi rivinvaihtoa 162 ms välein | Android ja Swift | 189,00 | 360,00 | 446,05 | 2 428 ms | 0 | 0 |

Kaikki 18 A/B-yhdistelmää täsmäsivät kahden desimaalin tulostustarkkuudella ja millisekunnin aikatarkkuudella. Kiinniotto oli 939–983 ms. Erot virkistystaajuuksien välillä näkyvät myös vertailuversiossa. Pysähdyksiä, ylityksiä tai paluita ei havaittu. Tauot 300, 800 ja 2 000 ms testattiin erikseen.

Nopeassa kokeessa vaihdettiin TakeReplay-syötteeksi 1–6 kokonaista riviä ajanhetkillä 162–972 ms ja mitattiin viimeisestä muutoksesta 5,8 riviin. Kaikki yhdeksän yhdistelmää täsmäsivät. Noin 6,17 rivin sekuntivauhti ylittää 2,1 rivin nopeusrajan. Lukupaneeli voi tällöin jäädä lähes viisi riviä jälkeen. Kiinniottoaikaa ei pidä tulkita puheentunnistuksen viiveeksi.

Yksityisessä rinnakkaisajossa annettiin samat 8 312 aiemmin kirjattua tapahtumaa Androidin ja Swiftin kohdistimille samalla valmiilla rivityksellä. Molemmat hyväksyivät 1 694 tapahtumaa. Eroja etenemispäätöksessä, rivissä, sanakohdassa tai valmiustilassa oli 0. Toistuvan ilmauksen tasapistetilanne aiheutti aluksi ylimääräisen siirtymän, jonka korjasin suosimalla jo luettua lähiosumaa. Alkuperäisiä tekstejä ja tunnistuksia ei jaeta. Avoimet kokeet käyttävät synteettistä sisältöä. Yksityinen vertailu ei testannut Applen puhemalleja tai puhelimen rivitystä.

## Kohdat 01–28

Ydin tarkoittaa Swift-paketin automaattitestiä. Näkymä tarkoittaa simulaattorissa piirrettyä tilaa. Kooditarkastus tarkoittaa, että toimintopolku on luettu, mutta mainittua tilannetta ei ole ajettu. Viimeinen sarake rajaa näytön. Yhtään kohtaa ei ole hyväksytty fyysisen laitteen kokeella.

| Kohta | Toteutettu | Koe ja ympäristö | Vielä todennettava |
|---|---|---|---|
| 01 | Kyllä, yksi liike ja viimeisten osumien tahti | Ydin, A/B ja nopea koe | Kuvauksen aikainen piirtonopeus |
| 02 | Kyllä, jarrutus ja jatko | Ydin, 300 / 800 / 2 000 ms | Puhujan tauot |
| 03 | Kyllä, lyhyiden rivien pienempi ennakko | Ydin, lyhyet rivit ja nopeat vaihdot | Luettavuus puheessa |
| 04 | Kyllä, viimeinen näkymä säilyy, video erillinen | Ydin, valmistuminen ja liikeraja, tilojen kooditarkastus | Viimeinen sana ja jatkuva tallennus |
| 05 | Kyllä, alkuperäinen teksti ja sanaympäristö | Ydin, Omid, Haimoo Roastery, Rajamäki ja Rajamaki | Paikallisen mallin osumat |
| 06 | Kyllä, epävarman osatuloksen vahvistus | Ydin, vaihtuva tulos, heikko sana ja vanha osuma | Tunnistimen todellinen viive |
| 07 | Kyllä, haku eteenpäin harvinaisilla sanoilla | Ydin, omat sanat ja kuuden rivin ohitus | Uudelleenlöytäminen eri aksenteilla |
| 08 | Kyllä, toiston ja korjauksen suodatus | Ydin, toisto ja itsekorjaus | Puhuttu toisto |
| 09 | Kyllä, leveys ja vaakasijainti | Kooditarkastus, Workspace ja Panel | Asetusten säilyminen ja katsekontakti |
| 10 | Kyllä, 3/4 riviä ja pystysäätö | Näkymä, oletus pysty- ja vaakakoossa | Fyysinen lovi, linssi ja suunnanvaihto |
| 11 | Kyllä, peittävyys, merkki ja rivisävyt | Näkymä, tumma tausta | Päivänvalo ja hämärä |
| 12 | Kyllä, ilmausrajat ja alkuperäiset sanaindeksit | Ydin, pitkä sana ja kolme leveyttä | Eri näyttöjen kirjasinmitat |
| 13 | Kyllä, tekstitauko erillään videosta | Tilatesti ja taukonäkymä | Ajastin ja ääni oikeassa otossa |
| 14 | Kyllä, paneelin kosketus pois, kuvausvalikko, kameran vaihto ennen ottoa | Näkymä ja kooditarkastus | Kosketukset ja kameran vaihto |
| 15 | Kyllä, tasoitettu RMS ja piilotus | Synteettinen ääninäyte ja näkymä | Oikea mikrofonitaso |
| 16 | Kyllä, rivipainikkeille varattu oma tila | Näkymä, 375 × 667 ja suuri säädinteksti | VoiceOver ja suurimmat saavutettavuuskoot |
| 17 | Kyllä, uusi otto ja valittu kohta, erilliset tunnisteet | Ydin, vanha tapahtuma ja paluu alkuun | Toistuvat kameraotot |
| 18 | Kyllä, vahvistus kuva- ja ääninäytteistä sekä kuuntelusyötteestä | Tilatesti, kirjoitin ja näkymä | Ensimmäinen sana ja mallin käynnistys |
| 19 | Kyllä, heti, 3 tai 5 s ja peruutus | Ydin, peruutus, myöhäinen tapahtuma ja tuplakäynnistys | Tiedostojen määrä puhelimella |
| 20 | Kyllä, harjoittelu kameralla ja ilman | Näkymä ja kooditarkastus, kirjoitus vain erillisellä aloituksella | Luvat ja paluu alkuun |
| 21 | Kyllä, oma tekstinäyte, erillinen editorikoko ja palautus | Kooditarkastus, samat Panel-mitat | Säätöjen käyttö puhelimessa |
| 22 | Kyllä, paikalliset luonnokset ja kumoaminen | Ydin, kopio, JSON, kieli, poisto, liittäminen ja kumoaminen | Uudelleenkäynnistys ja täysi levy |
| 23 | Kyllä, arvio erillään liikkeestä | Ydin, 27 sanaa ja 135 sanaa/min → 12 s | Ei laskennan esteitä |
| 24 | Kyllä, kappalevalinta, alku ja uudelleenrivitys | Ydin, sanaindeksi säilyy | Kirjasinkoon vaihto kesken puheen |
| 25 | Kyllä, näytekatko, hiljaisuus ja epävarma osuma erikseen | Ydin, hiljaisuus, signaalin ja varoitusten kooditarkastus | Irrotus ja varoitus aalto piilotettuna |
| 26 | Kyllä, viimeistely ja raitojen, keston ja toistettavuuden tarkistus | Kirjoitinkoe, keskeytysmerkintä ja avaaminen uudelleen | Oikea keskeytys, huulisynkroni ja täysi levy |
| 27 | Kyllä, katselu, vienti, uusinta ja aiemmat otot | Tulosnäkymä ja viennin kooditarkastus | Kuvat-vienti ja epäonnistunut vienti |
| 28 | Kyllä, lupapyynnöt käytön mukaan ja levytilan seuranta | Kooditarkastus, Studio ja käyttötarkoitustekstit | Lupien epääminen, palautus ja tilaraja |

## Viive ja puhemoottori

Kielen tuki tarkistetaan laitteessa. Ensisijainen on asennettu SpeechTranscriber ja SpeechAnalyzer iOS 26:ssa. Vaihtoehto on paikalliseksi pakotettu SFSpeechRecognizer. Jos tuki puuttuu, käytössä ovat käsisäätimet. Tunnistimen peruuntuminen ei käske pysäyttää kirjoitinta. Sovellus ei lataa malleja, joten latauksen peruutusta ei ole testattavana. Molempien kielten offline-valmius jää avoimeksi. Mallivalinnan jatkokriteerit ja Applen rajapinnat ovat [käyttöohjeessa](README.md).

| Kieli ja tila | Puhuttu loppu → osuma | Osuma → näkyvä liike | Liike → tasaantuminen |
|---|---|---|---|
| fi-FI, esikatselu | n = 0 | n = 0 | n = 0 |
| fi-FI, kuvaus | n = 0 | n = 0 | n = 0 |
| en-US, esikatselu | n = 0 | n = 0 | n = 0 |
| en-US, kuvaus | n = 0 | n = 0 | n = 0 |

Fyysisiä havaintoja ei ole, joten mediaani, p95 ja suurin arvo puuttuvat kaikista yllä olevista sarakkeista. Virheelliset hypyt pitää laskea erikseen vertaamalla luettua kohtaa lokin sanaindeksiin. Moottorin arvio sanan lopusta, viimeisimmän äänipuskurin aika ja ensimmäinen liikkunut piirtoaskel eivät yksin osoita todellista ääni–näyttöviivettä.

### Aikaleimattujen osumien liike simulaatiossa

Toistin 8 312 tunnistustapahtuman sarjan kymmenellä aikajanalla MotionReplay.java-kokeen tapaan. Simuloitu riviväli oli 108. Rajasin molemmilla alustoilla lopun näkyvään neljän rivin sivuun. Androidin alkuperäisessä MotionReplay-kokeessa ylärajana oli viimeinen rivi. Osuma-aika on tässä tallennetun tunnistustapahtuman aika. Ensimmäiseksi siirtymäksi laskettiin ensimmäinen sitä seuraava askel, joka muutti laskennallista sijaintia. Mukana on myös valmiiksi liikkeessä olevan paneelin askelia.

| Hz | Tavoitteen muutoksia | Osuma → askel, mediaani / p95 / maksimi (ms) | Tasaantumisia | Askel → pysähdys, mediaani / p95 / maksimi (ms) |
|---:|---:|---:|---:|---:|
| 60 | 1 505 | 7 / 15 / 16 | 12 | 1 750 / 2 867 / 2 867 |
| 90 | 1 505 | 5 / 10 / 11 | 12 | 1 767 / 2 878 / 2 878 |
| 120 | 1 505 | 4 / 7 / 8 | 12 | 1 779,5 / 2 875 / 2 875 |

Uusi tavoite korvasi edellisen 1 493 kertaa ennen tasaantumista. Jäljelle jäivät kymmenen lopetusta ja kaksi välipysähdystä. Välipysähdykset osuivat molemmilla alustoilla samoihin yli kahden sekunnin osumaväleihin (1 941–4 266 ms ja 4 820–8 345 ms). Suurin ero, 6,86 riviä, syntyi pitkän ohituksen yhteydessä. Huippu oli 2,1 riviä/s. Pitkällä 446 sekunnin tapahtumasarjalla ei ollut välipysähdyksiä Androidin vertailussa. Kokeessa ei tallennettu videota. Taulukosta ei voi päätellä, milloin uusi kohta näkyy puhelimen näytöllä.

## Laitetestin työlista

Kaikki alla olevat kokeet ovat avoimia. Asenna [ohjeen](README.md) mukaan. Avaa Mittarit, poista edellisen kokeen loki ja tarkista moottori ja kieli ennen ottoa. Kirjaa jokaisesta ajosta päivä, malli, iOS, koonti, kieli, moottori, kuvaustila, resoluutio, kuvataajuus, suunta, lämpötilavaroitukset sekä kohdat, joissa lukija joutui odottamaan, koskemaan näyttöön tai toistamaan sanoja.

1. Harjoittele kummallakin kielellä kameralla ja ilman. Kuvaa kolme lyhyttä ottoa kummallakin kielellä. Varmista ensimmäinen sana, nopeutukset, nimet, toistot, korjaukset, ohitukset, tauot, katseen suunta ja peilaus. Kokeile taka- ja etukameraa, vaaka- ja pystyasentoa, päivänvaloa ja hämärää.
2. Kuvaa lentotilassa vähintään viisi minuuttia kumpaakin kieltä mallien ollessa paikallisesti käytettävissä. Tarkista ääni, viimeinen sana, huulisynkroni alussa ja lopussa sekä ettei paneeli näy tallenteessa.
3. Tee kolme peräkkäistä ottoa. Peruuta lähtölaskenta, käytä tekstitaukoa, siirry käsin, jatka valitusta kohdasta ja kokeile uutta ottoa. Varmista vanhojen tulosten hylkäys, ajastin, erilliset tiedostot, VoiceOver, vähennetty liike sekä suuri tekstikoko.
4. Kokeile puhelua, laitteen irrotusta, taustalle siirtymistä, vähäistä tallennustilaa, puuttuvaa mallia ja lupien epäämistä ja palauttamista. Avaa keskeytynyt otto historiasta. Tarkista alkuperäisen säilyminen myös epäonnistuneen Kuvat-viennin jälkeen.
5. Tallenna aikaviite äänelle ja näyttöhavainnolle, vie loki tietoisesti ja laske jakaumat ajamalla `python3 latency.py mittaus.csv sanojen_loput.csv` ios-hakemistossa. Ohjeessa kuvataan viitteen muoto. Säilytä aineisto paikallisesti.
