# Kameraprompti 1.2.0 – Android-puhelintesti

**Hyväksyntä odottaa puhelintestiä.** CPH2415 ja Android 15 eivät olleet käytettävissä. Tietokoneella viive lyheni selvästi englanniksi. Puheesta näytölle ulottuvaa 300 ms tavoitetta, videon äänenlaatua ja tahdistusta ei ole vahvistettu.

## Asennus ja ensimmäinen testi

1. Asenna **Kameraprompti-1.2.0.apk** nykyisen version päälle. Paketti on fi.kameraprompti, versio 120, Android 10 tai uudempi, arm64-v8a. Testiallekirjoitus vastaa tarkastettua 1.1.1-pakettia (111). Jos Android torjuu päivityksen, säilytä vanha asennus ja käsikirjoitus. Ensimmäinen englannin käynnistys purkaa mallin sovelluksen omaan tilaan.
2. Varmista etusivulta **1.2.0**, valitse **English** ja **Näytä mikrofonin ja tunnistuksen mittarit**. Käytä omaa samaa käsikirjoitustasi molemmissa kokeissa. Mukana on myös lyhyt englanninkielinen koeteksti. Ota omasta tekstistäsi kopio ennen sen vaihtamista.
3. Valitse **Kamera ja tallennus**. Odota kuuntelun alkamista. Lue normaalivauhtia esikatselussa. Sulje ja avaa sama käsikirjoitus uudestaan alusta. Paina **Tallenna**, lue samalla tavalla pysähtelemättä ja jatka myös virheen jälkeen. Paina **Lopeta**, odota tallennuksen valmistumista ja valitse **Sulje**.
4. Valitse **Jaa mittausloki 1.2.0**. Tiedostoon Kameraprompti-1.2.0.csv jäävät molemmat kokeet. Kerro, millä sanoilla ensimmäinen ongelma tuli ja kuuluuko oma puhe videolta. **CSV sisältää puheesta tunnistettua tekstiä.** Jaa yksityisesti, älä liitä julkiseen GitHub-ongelmaan. Lokin voi tyhjentää etusivulta. Tyhjennys koskee tämän version lokia.
5. Jos peruskoe toimii, tee alla luetellut poikkeamat sekä vähintään viiden minuutin yhtenäinen kuvaus. Tarkista äänen katkot, särö ja huulisynkronointi videolta. Alun ja lopun taputukset auttavat havaitsemaan tahdistuksen muutoksen. Tee myös suomeksi lyhyt koe ilman tallennusta ja tallennuksen kanssa.

**Todellinen viive** saadaan kuvaamalla toisella laitteella samalla kertaa prompterin näyttö ja lukijan ääni, mielellään 60 kuvaa/s. Merkitse jokaisen luetun näyttörivin viimeisen sanan loppu ääniraidalta ja ensimmäinen kuva, jossa seuraava rivi on aktiivinen. Vähennä loppuaika kuvan ajasta. Miinusmerkkinen arvo tarkoittaa ennakointia. Tarkista erityisesti ensimmäinen minuutti ja viimeinen minuutti. Sovelluksen omaan videoon ei piirretä tekstiä. Puhelimen automaattinen rivitys voi poiketa koetekstin tiedostoriveistä.

## Mitä 1.1.1:stä löytyi

Tarkistin lähtöpaketin version 1.1.1 (111) ja käytin sitä vastaavaa lähdekoodia 3d42b4a. Puhelimeen asennettua versiota ei voi päätellä lähetetystä rivistä. Projektin päähaara ei sisällä tätä kehitysversiota. Tässä luonnoksessa on erillinen 1.2.0-lähdekoodipaketti.

- **Tunnistuksen työmäärä ylitti käsittelytahdin.** Englanti välitettiin oikein tunnistimelle. Vanha versio pyysi puheesta noin 250 ms välein uutta, enintään 3 s mittaista päällekkäistä ikkunaa. Whisper Small q5_1 teki koko tunnistuksen uudestaan ilman osatuloksia. Yksi pyyntö sai odottaa. Keskeneräinen tunnistus palautti silti jo vanhentunutta tekstiä. Vertailussa 107 pyynnöstä ehti käsittelyyn 19. Aiemman 1.0-puhelintestin 4 595 ja 12 870 ms olivat tunnistusaikoja, piirtämiseen kului vain 13–18 ms. Kumpikaan näyte ei mitannut onnistunutta rivinvaihtoa.
- **Äänen saanti tallennuksessa jäi epävarmaksi.** Aiempi tunnistin avasi oman AudioRecordin CameraX:n rinnalle. Lokista ei selviä, mykistyikö se tai tuliko katkoksia. Mono-PCM16 ja muunnos 48, 44,1 tai 16 kHz:stä 16 kHz:iin olivat periaatteeltaan oikein. Suotimen toistuva laskenta kulutti turhaan aikaa. Videon enkoodauksen vaikutusta juuri tällä puhelimella ei voitu eristää.
- **Seuranta saattoi lukittua jo luettuun kohtaan.** Lähiosuma saattoi estää paremman osuman haun kauempaa. Aiemmin jo käytössä ollut joustava sanavertailu ei riittänyt tilanteessa, jossa tunnistin toimitti harvoin uusia sanoja.
- **Lähetetty CSV vastaa 1.1:n viiveet.csv-tiedostoa.** Sen otsikko päättyy kenttään `kuultu`. Versiossa 1.1.1 vanhan tiedoston sai erillisellä **Jaa 1.1-loki** -painikkeella. Uuden mittaukset.csv:n otsikko päättyi kenttään `havainto`. Vanha toteutus kirjasi automaattisen rivinvaihdon vasta piirron yhteydessä ja jumin erikseen. 8 305 ms on jumi-ilmoituksen hetki istunnon alusta. Ääniraja oli ylittynyt ilman etenemistä, mutta tyhjä Kuultu ei osoita mikrofonin olleen mykkä. Lisäksi uusi piirto saattoi korvata aiemman odottavan lokikirjauksen. Toimitetusta tiedostosta ei voi varmistaa, minkä istunnon tapahtumia siinä oli tai miksi juuri nähdyt vaihdot puuttuvat.

## Mitä muutettiin

- Englannissa [Vosk small-en-us-0.15](https://alphacephei.com/vosk/models) käsittelee saman äänivirran taustasäikeessä noin 80 ms paloina. [Osatulokset](https://raw.githubusercontent.com/alphacep/vosk-api/master/src/vosk_api.h) otetaan käyttöön heti. Käsikirjoituksesta muodostetaan sanasto, johon sisältyy tuntemattoman puheen vaihtoehto. Malli voi silti arvata käsikirjoituksen sanoja väärin. Erisnimet, numerot ja aksentit vaativat lisätestiä. Kuultu näyttää viimeisimmän kohdistukseen annetun tekstin. CSV sisältää myös tyhjät ja hylätyt tulokset.
- Videota kuvattaessa tunnistin kopioi saman PCM16-äänen, joka annetaan CameraX:n AAC-enkooderille. Alkuperäisen puskurin sisältö, lukukohta ja aikaleima säilyvät. Esikatselussa käytetään omaa mikrofonia. Mono ja stereo muunnetaan 16 kHz:n monoksi. Toteutus käyttää CameraX 1.4.1:n sisäistä rajapintaa, joka on tarkistettava kirjastoa päivitettäessä.
- Äänijonossa on enintään kahdeksan kamerapakettia ja tunnistukseen jonossa viisi englannin palaa. Hävikki tai tilan vaihto katkaisee tunnistuksen jatkuvuuden. Yli 600 ms vanha englannin tulos hylätään. Suomessa säilyy Whisper ja yksi odottava ikkuna, jonka ikäraja on 3 s. Molemmat mallit sisältyvät APK:hon. Internet-lupaa ei tarvita.
- Kohdistus vertaa enintään 14 viimeistä sanaa paikallisesti Smith–Waterman-menetelmällä. Se sallii puuttuvat, toistuneet ja likimääräiset sanat. Kauempaa haetaan harvinaisilla sanoilla ja vaaditaan vahvempi usean sanan osuma. Alustava viimeinen sana vahvistetaan seuraavalla äänipalalla tai seuraavan rivin osumalla. Ajastin ei siirrä tekstiä. Automaattinen seuranta ei peruuta.
- Lokin kirjoitus tapahtuu taustalla. Jakaminen odottaa jonotettuja kirjauksia. Tallennuksen lopetus ei tyhjennä tiedostoa. Jo tehdyn päätöksen kirjaus säilyy myös korvautuneessa piirrossa. Vanhat tiedostot jätettiin puhelimeen ja etusivu jakaa vain tämän version lokin.

## Mittaustulokset

Sama 28,825 s englanninkielinen 12 rivin äänite molemmille versioille. Mittasin päätöksen ajankohdan suhteessa kunkin puhutun rivin loppuun. Loppu määritettiin synteettisen äänen viimeisestä näytteestä, jonka itseisarvo ylitti 300 PCM16-yksikköä ennen lisättyä taukoa. Myös liian aikaiset vaihdot laskettiin poikkeamiksi.

| Koe | Päätöksen mediaani rivin lopusta | Alle 300 ms kumpaankin suuntaan | Huomio |
| --- | ---: | ---: | --- |
| 1.1.1 normaali | +1 857 ms | 0/11 | +1 268…+2 372 ms |
| 1.2.0 normaali | −37 ms | 11/11 | −256…+163 ms |
| Stereo, 1 024 näytettä/kanava | −12 ms | 11/11 | Kameratulon muotoa jäljittelevä syöte |
| 1,32-kertainen nopeus | +46 ms | 11/11 | Pisin myöhästyminen 252 ms |
| Sana pois | −82 ms | 8/11 | Kolme liian aikaista |
| Toinen rivi pois | −45 ms | 8/10 | Kaksi liian aikaista |
| Ilmauksen toisto | −38 ms | 11/11 | Ei peruutusta |
| 3,1 s tauko ja jatko | −81 ms | 10/11 | Edellinen rivi valmistui +49 ms, ei ylimääräistä siirtoa tauolla |
| Jatko riviltä 8 | −226 ms | 5/5 | Löytyi riviltä 2 suoraan riville 8 |
| 7 min 26 s, 192 riviä | −69 ms | 180/191 | Kymmenen liian aikaista, yksi +669 ms |
| Sama ja rinnakkainen videoenkoodaus | −69 ms | 180/191 | Pisin myöhästyminen 670 ms |

Ohitetulle riville ei ole puhutun rivin loppua. Hyppyä ei laskettu viivetilastoon. Pitkässä testissä ensimmäisten 40 vaihdon mediaani oli −26 ms ja viimeisten 40 vaihdon −71 ms. Kasvavaa viivettä ei havaittu. Pitkän testin 191 vaihtoa etenivät yhden rivin askelin.

**Mittauksen rajat** ovat olennaiset. Linux x86-64 -testi käytti 48 kHz PCM-ääntä, sovelluksen muunninta, puherajaa, tunnistinta ja kohdistusta. Pakettien aika eteni näytemäärän mukaan, ja käsittelyaika mitattiin kellosta. Mukana ei ollut puhelimen mikrofonia, Androidin ajoitusta, CameraX:ää tai näyttöä. Linuxin Vosk oli 0.3.45 ja Androidin 0.3.75 samalla englannin mallilla. Vanhan Whisper-kutsun mediaani oli 1 574 ms. Uudessa 360 lyhyen palan käsittelyajan mediaani oli 0,3 ms ja 95. prosenttipiste 6,9 ms. Nämä ovat erikokoisten töiden suoritusaikoja. Osatuloksen muodostuminen vaatii useita paloja.

Rinnakkaiskokeessa FFmpeg teki erillistä yksiväristä 1080p/30 H.264-videota samalla äänellä ilman reaaliaikarajoitusta. Kuvan ja AAC-äänen aikaleimat alkoivat nollasta, kestot olivat 446,200 ja 446,208 s. Ääniraita purkautui virheittä. Tämä mittaa prosessorikuormaa vain suuntaa antavasti. Viiden minuutin jatkuva kuvaus ja äänen tahdistus puhelimella ovat edelleen kokeilematta.

### Tunnistuksen luotettavuus

- Oikealla noin 11 sekunnin englanninkielisellä puheäänitteellä molemmat etenivät viisi kertaa. Ensimmäinen päätös tuli 3 474 ms ja 1 941 ms äänitteen alusta. Osatulos muuttui kesken lauseen. Eteneminen yksin ei osoita litteroinnin oikeellisuutta.
- Kymmenen sekunnin hiljaisuus ja eri aiheesta puhuttu englanti tuottivat kumpikin nolla vaihtoa. Jälkimmäisessä tunnistin arvasi muun muassa ruoanlaittosanoja. Yksittäistä sanaa ei pidä tulkita varmaksi osumaksi.
- Suomeksi läpäistiin kohdistuksen regressiotesti. Oikeasta 12 sekunnin suomenkielisestä äänitteestä ajettiin seitsemän kolmen sekunnin Whisper-ikkunaa. Kutsut kestivät 1 446–1 685 ms ja mukana oli virhetulkintoja. Suomen reaaliaikaisuutta ei ole osoitettu.
- Käyttäjän omaa äänitettä ja alkuperäistä käsikirjoitusta ei ollut mukana. Koeääni luotiin projektin englanninkielisestä testitekstistä FFmpegin Flite-puhesynteesillä. Äänitesti toistettiin, ja poikkeamien määrät pysyivät samoina.

## Lokin tulkinta

Puhelimen CSV:ssä on 41 kenttää. Rajaa `istunto`, `tila` ja `kieli`. Yhdistä saman `kierros`-tunnisteen aloitus ja tulos. Tapahtuma-aika on `unix_ms`, muut aikaleimat ovat millisekunteja istunnon alusta. Rivinumerointi alkaa yhdestä. Tyhjä arvo tarkoittaa puuttuvaa tai tapahtumaan soveltumatonta mittausta.

- Tarkista aluksi `rms`, `hz`, `kanavat`, mikrofonin tilarivit ja mahdolliset CameraX-virheet. Tarkista sitten `kadonneet_paketit`, `puskuri_ms`, `aanen_ika_ms` ja `tunnistus_kesto_ms`. Puskuriaika sisältää näyteikkunan ja jäljellä olevat kamerapaketit. Odottavat tunnistukset näkyvät äänen iässä ja hylkäyksissä.
- Vertaa `kuultu`- ja `osatulos`-kenttiä oikeasti luettuun kohtaan. Katso `edellinen_rivi`, `ehdotettu_rivi`, `uusi_rivi`, `pisteet`, `syy` ja `virhe`. Pisteet kuvaavat sanajonon osumaa, eivät prosenttivarmuutta.
- `nakyma_kesto_ms` mittaa valinnasta piirtoon. `aanesta_nayttoon_ms` alkaa käsitellyn äänipalan lopusta. `puhekehyksesta_piirtoon_ms` alkaa viimeisimmästä puherajan ylityksestä. Jatkuvassa puheessa se voi jo kuulua seuraavaan sanaan. Mikään näistä ei yksin mittaa viimeisen sanan lopusta näytön fyysiseen vaihtumiseen kuluvaa aikaa.
- Ladattava Kameraprompti-1.2.0-mittaukset.csv on erillinen tietokonevertailu. Siinä on käsitellyt kierrokset ja laskettu `ero_ms` vain mitattaville vaihdoille. Koenimi real tarkoittaa oikeaa englanninkielistä näytettä. Tiedostossa ei ole puhetekstiä.

## Käännös ja testien toisto

Yhteensä 32 JVM-testiä läpäistiin. Ne kattavat muun muassa äänen muunnosta, jonotusta, kameran puskurin ja aikaleiman säilymistä, vanhoja tuloksia, kohdistusta ja CSV-muotoa. Kameraa jäljittelevä testi käyttää testipuskuria. APK:n allekirjoitus, pakettinimi, versio, mallien ja natiivikirjastojen mukanaolo tarkistettiin.

Lähdepaketissa ei ole allekirjoitusavainta eikä isoja mallibinaareja. Käytä JDK 17:ää, Gradle 8.11.1:tä, Android SDK 35:tä, NDK 27.2.12479018:aa ja CMake 3.22.1:tä. Aseta WHISPER_SOURCE_DIR osoittamaan whisper.cpp v1.8.3:n lähdehakemistoon (2eeeba56e9edd762b4b38467bab96c2517163158). Sijoita ggml-small-q5_1.bin polkuun app/src/main/assets/puhe.bin. SHA-256 on ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb.

Aja sovellus-hakemistossa seuraavat komennot. Viimeinen toistaa uuden englannin synteettiset äänikokeet Linux x86-64:ssä. Se tarvitsee JAVA_HOME- ja ANDROID_HOME-muuttujat, g++:n, curlin, unzipin, Python 3:n ja FFmpegin Flite-tuella. Lataukset tarvitaan vain rakentamiseen ja testeihin.

```sh
./hae-englanti.sh
gradle :app:assembleDebug :app:testDebugUnitTest :core:test :core:jar
./test/replay.sh
```

Testi-APK:n SHA-256 on `1d4b228ff4007aac460435831bff27014bf49a7509d3992e0e8c3849a7356c76`.
