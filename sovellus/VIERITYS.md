# Kameraprompti 1.3.0 – sulava vieritys

[Tehtävä #6](https://github.com/Haimoo-labs/teleprompt/issues/6) odottaa puhelintestiä. Asenna **Kameraprompti-1.3.0.apk** version 1.2.0 päälle. Tarkistin pakettinimen fi.kameraprompti, versiotunnuksen 130, arm64-v8a-tuen ja saman testiallekirjoituksen. Aiemman version voi jättää asennetuksi päivityksen ajaksi.

## Muutos

Versio 1.2.0 sijoitti uuden aktiivisen rivin heti lukumerkin kohdalle. Nyt vahvistettu sanakohta päivittää yhtä vieritystavoitetta. Teksti liikkuu yhtenä pintana, ja korostus siirtyy pehmeästi kiinteän lukumerkin ympärillä. Uusi osuma säilyttää liikkeen nopeuden. Vauhti mukautuu vahvistettuun etenemiseen, ja puhetauolla liike hidastuu viimeiseen tavoitteeseen. Napautus pysäyttää heti. Pyyhkäisy siirtää suoraan myös taaksepäin.

Piirto seuraa näytön virkistystä. Laskenta käyttää kulunutta aikaa, enintään 40 ms kerrallaan, ja nopeusraja on viisi riviväliä sekunnissa. Pysähdyksissä ei pyydetä uusia animaatiokehyksiä. Tekstin rivitys ja riviväli lasketaan näkymän koon ja fontin mukaan. Androidin tekstikoon muutos voi nyt muuttaa rivitystä. Saman tekstin seuraava lukematon sana säilyy uudelleenrivityksessä.

## Suoritetut kokeet

- Lähtökoodi 6a2a626 vastasi tarkistussummaltaan jaettua 1.2.0-lähdepakettia. Puhemallit, Vosk, osumien hyväksyntä, Kuultu-kenttä sekä kameran ja äänityksen toteutus säilyivät. Natiivikirjastojen ainoat erot olivat kahden kirjaston käännöstunnisteet.
- **38 JVM-testiä läpäistiin**. Mukana olivat hidas, tasainen ja nopea eteneminen, kaksi vaihtoa 162 ms välein, kahden rivin hyppy, 100 ms piirtojen välit, hiljaisuus, pysäytys kesken liikkeen, jatkaminen, käsin paluu, pitkä teksti, koon ja leveyden vaihto sekä viimeinen rivi.
- **8 312 tunnistustapahtuman vertailussa** rivi, sanakohta ja etenemispäätös täsmäsivät 1.2.0:n kanssa joka kerta. Seuranta eteni 1 694 kertaa. Myös sama ääniajo samassa koejärjestyksessä tuotti samat kohdistukseen välitetyt tekstit. Eri järjestyksessä ajetussa kuormituskokeessa viiden tapahtuman tekstikenttä poikkesi, rivit täsmäsivät edelleen. Kokeissa käytettiin synteettistä englantia ja lyhyttä oikeaa englanninkielistä puheäänitettä.
- **7 min 26 s:n äänikoe** eteni 191 rivinvaihtoa. Samalla tietokone pakkasi erillisen 1080p/30-testikuvan ja saman äänen H.264/AAC-videoksi. Videon kesto oli 446,200 s, äänen 446,208 s. Ääniraita purkautui virheittä. Koe ajettiin nopeutettuna Linuxissa, jossa Vosk on 0.3.45 ja Android-paketissa 0.3.75. Puhelimen kamera, näyttö ja mikrofonin ajoitus eivät olleet mukana.

### Näkyvän liikkeen simulaatio

Taulukossa on suurin yhden kuvan siirtymä prosentteina rivivälistä. 1.2.0:n yhden rivin vaihto siirsi tekstiä 100 % kerralla. Uusi simulaatio käytti sovelluksen omaa liikelaskentaa ja 108 pikselin riviväliä. Tavoitetta ei ylitetty eikä liike peruuttanut.

| Luenta | 60 Hz | 90 Hz | 120 Hz |
| --- | ---: | ---: | ---: |
| Normaali | 2,49 % | 1,71 % | 1,31 % |
| Nopea | 3,55 % | 2,41 % | 1,89 % |
| Pitkä | 2,61 % | 1,81 % | 1,41 % |
| Hiljaisuus | 0 % | 0 % | 0 % |

Pitkän kokeen suurin ero tavoitteen ja näkyvän sijainnin välillä oli puoli riviväliä. Liike tasaantui lopullisesti 841 ms viimeisestä tavoitemuutoksesta. Usean rivin ohitus vaatii enemmän kiinniottoaikaa. Liitteen CSV kuvaa simuloitua liikettä. Tunnistuksen viive ja tekstin liikkeen tasaantumisaika ovat erillisiä mittauksia.

## Vielä puhelimella

1. Valitse **English** ja **Kamera ja tallennus**. Lue sama teksti ensin esikatselussa ja sitten videota tallentaen. Kokeile normaalivauhtia, lyhyitä rivejä, nopeutusta, hiljaisuutta ja kahden rivin ohitusta. Tarkista erityisesti katseen pysyminen kameran lähellä.
2. Kokeile napautustaukoa kesken liikkeen, jatkamista, pyyhkäisyä taakse ja viimeistä riviä. Tarkista Androidin tekstikoon vaihto erikseen. Tee myös vähintään viiden minuutin kuvaus ja tarkista äänen laatu sekä huulisynkronointi alussa ja lopussa.
3. Valitse **Lopeta**, odota tallennuksen valmistumista ja valitse **Sulje → Jaa mittausloki 1.3.0**. Jaa CSV yksityisesti, koska se sisältää puhetekstiä. Kerro, missä kohdassa huomasit mahdollisen nykäyksen.

Puhelimen lokissa tunnistuksen rivi ja sanakohta näkyvät erillään Vieritys-tapahtumista. Niiden havainto-kentässä ovat sijainti, tavoite, riviväli, nopeus ja pisin piirtoväli millisekunteina. Näytteitä kirjataan noin 100 ms välein liikkeessä ja pysähdyttäessä. Piirtoväli kuvaa sovelluksen piirtoa, näytön todellista sulavuutta arvioidaan laitekokeessa.

Lähdepaketin käännös- ja malliohjeet ovat tiedoston MITTAUKSET.md lopussa. Aja lisäksi test/replay.sh, joka toistaa synteettiset puhe- ja liikekokeet. Testi-APK:n SHA-256 on `1753f4e81bf136486615452b101e4219bfa5992648d12779b4f0cb3980a55daf`.
