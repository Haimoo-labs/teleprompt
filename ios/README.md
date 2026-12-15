# Kameraprompti iPhonelle

SwiftUI, iOS 17 tai uudempi. [Testiraportti](TESTIRAPORTTI.md) · [Toimeksianto #9](https://github.com/Haimoo-labs/teleprompt/issues/9)

## Avaa Macilla

Tarvitset Xcoden, iOS-simulaattorin, XcodeGenin ja omaa iPhonea varten kehittäjäallekirjoituksen. Projekti ja jaettu Kameraprompti-scheme luodaan versionhallinnassa olevasta project.yml-tiedostosta. Generoitu projekti on kertakäyttöinen. Tee pysyvät muutokset lähteisiin tai project.yml-tiedostoon.

```sh
git clone --branch feat/kameraprompti-ios --single-branch https://github.com/Haimoo-labs/teleprompt.git
cd teleprompt/ios
brew install xcodegen
xcodegen generate
open Kameraprompti.xcodeproj
```

1. Valitse Kameraprompti-sovelluskohde ja **Signing & Capabilities**. Valitse oma Team ja automaattinen allekirjoitus. Anna oma yksilöllinen Bundle Identifier, jos fi.haimoo.kameraprompti ei ole käytettävissä. Älä siirrä varmenteita tai yksityisavaimia repoon.
2. Liitä iPhone Maciin. Salli luottamus ja tarvittaessa kehittäjätila. Valitse oma iPhone ajokohteeksi ja käynnistä **Product → Run**.
3. Tarkista käyttöjärjestelmä ja kielituki laitteella. iOS 17 on koontikohteen vähimmäistaso. iOS 26:n SpeechAnalyzer-haara käännetään Swift 6.2:lla tai uudemmalla. Testausympäristöön suositellaan Xcode 26.3:a tai uudempaa.

TestFlight on erillinen omistajan jakeluvaihe. Käytä omistajan hyväksymää Apple Developer -tiimiä, tuotetunnusta ja allekirjoitusta. Tarkista ensin laiteraportti, versionumerot ja sovelluksen kuvake. Tee Xcodessa Archive ja validoi arkisto Organizerissa. Vasta jakeluluvalla toimita se App Store Connectin TestFlight-osioon. Tässä työssä ei ole tehty jakelua tai kutsuttu testaajia.

## Käyttö

- Kirjoita tai liitä käsikirjoitus. Valitse Suomi tai English (US). Luonnos ja kieli tallentuvat laitteelle. Asiakirjakuvakkeesta saat uuden luonnoksen, kopion ja poiston. Kumoa palauttaa edellisen version erilliseen luonnokseen. Kestoarvio käyttää asetusten lukutahtia.
- Valitse aloituskappale ja säädä lukupaneelin teksti, leveys ja sijainti kameran mukaan. Valitse kolme tai neljä riviä. Editorin koko säädetään erikseen.
- Harjoittele ilman kameraa tai avaa esikatselu. Luvat pyydetään toimintoa käytettäessä. Jos paikallista puhemallia ei ole, käytä käsiohjausta. Puhemallin latauksia ei käynnistetä.
- Uusi otto alkaa alusta. Jatka tästä käyttää nykyistä kohtaa. Lähtölaskennan voi perua. Odota videon Tallentaa-tilaa ja puheen Kuuntelee-tilaa. Tekstitauolla voi siirtyä käsin. Lopeta video punaisella neliöllä. Tekstin loppuminen ei pysäytä videota.
- Odota viimeistelyä. Tarkista tulos ja valitse halutessasi Tallenna Kuviin. Otokset säilyvät sovelluksessa omilla tiedostonimillään. Aiemmat otot löytyvät editorin valikosta. Vie tärkeät videot talteen ennen sovelluksen poistamista. Osittaisen tiedoston toistettavuutta ei voida taata.
- Mittarit avautuvat lisävalikosta. Esikatsele, vie jakovalikolla tai poista paikallinen loki. Lokissa on ajanhetkiä, kieli, moottori, lämpötilatila, satunnainen ottotunniste ja sananumeroita. Tallennus rajataan 5 megatavuun. Tyhjennä loki ennen uutta testisarjaa.

## Testaus

```sh
cd ios
swift test --package-path Core
python3 -B -m unittest test_latency
bash check.sh
```

Aja komennot repon juuresta. Kaksi ensimmäistä testiä toimivat myös Linuxissa. Viimeinen skripti tarvitsee macOS:n ja Xcoden. Se luo projektin, rakentaa ilman laiteallekirjoitusta, ajaa sovellustestit ja kerää tulokset output-hakemistoon. Kuvissa käytetään synteettistä esimerkkitekstiä. Tiedostokokeen syöte on testikuva ja siniääni.

Tallenna viety loki UTF-8-tekstitiedostona. Mittaa lisäksi synkronoidusta ääni- ja näyttöaineistosta sanojen loput samalle monotoniselle millisekuntiaikajanalle. Kirjoita viitetiedostoon otsikko `otto,sana,loppu_ms`. Käytä otto- ja sananumeroita lokista. Erottele saman sanan uusintaluvut omiin testiajoihinsa. Aja paikallisesti `python3 latency.py mittaus.csv sanojen_loput.csv`. Ilman viitetiedostoa ohjelma ohittaa todellisen puheviiveen. Moottorin arvio voi puuttua tai muuttua. Liikkeen alku on ensimmäinen siirtynyt piirtoaskel ja pysähdys viimeisen vahvistetun tavoitteen saavuttaminen. Jatkuvassa liikkeessä välitavoitteille ei synny pysähdystä. Tarkista todellinen näkyvä vaste näyttötallenteelta. Älä lähetä yksityistä aineistoa GitHubiin.

## Tekniikka ja oikeudet

Sovellus käyttää Applen SwiftUI-, AVFoundation-, Speech- ja Photos-rajapintoja. XcodeGen on [MIT-lisensoitu koontityökalu](https://github.com/yonaskolb/XcodeGen/blob/master/LICENSE). Ulkopuolista puhemallia ei jaeta. Paikalliset mallit kuuluvat käyttöjärjestelmään. [SpeechTranscriber](https://developer.apple.com/documentation/speech/speechtranscriber/installedlocales) valitaan vain tuetulle ja asennetulle kielelle. Muuten kokeillaan SFSpeechRecognizeria laitteen ilmoittamalla paikallisella tuella ja [pakotetulla paikallisella pyynnöllä](https://developer.apple.com/documentation/speech/sfspeechrecognitionrequest/requiresondevicerecognition). Puuttuva kieli tai epäonnistunut käynnistys johtaa käsiohjaukseen. Sovellus ei käynnistä verkkotunnistusta.

Jos kumpikaan palvelu ei riitä, seuraava vertailu tehdään samoilla FI- ja EN-äänitteillä kohdepuhelimella. Ehdokkaat ovat [whisper.cpp](https://github.com/ggml-org/whisper.cpp) ja [Vosk-mallit](https://alphacephei.com/vosk/models). Tarkista erikseen moottorin ja kielimallin lisenssi, iOS-tuki, jakeluoikeudet, latauskoko, muistinkäyttö, energiankulutus ja viive ennen jakelua. Android-tuloksista ei päätellä iPhone-suorituskykyä.
