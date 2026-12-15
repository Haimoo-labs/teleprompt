# Teleprompt / Kameraprompti

Puhetta seuraavan teleprompterin Windows-, Android- ja Safari-prototyypit sekä käyttöliittymäluonnokset.

| Kansio | Sisältö |
| --- | --- |
| [windows](windows/) | Windows 0.3:n alkuperäinen C#- ja C-lähdekoodi, ohje ja lisenssit |
| [android](android/) | Android 0.6:n APK:sta palautetut Java-tiedostot ja resurssit |
| [safari](safari/) | iPhonella kokeillun selainversion lähdekoodi |
| [design](design/) | Kelluvan paneelin, äänianimaation ja muistilappujen luonnokset |
| [paketit](paketit/) | Alkuperäisen Androidin APK:n ja Windowsin ZIPin palautus |

Muistilaput ovat käyttöliittymäluonnoksia. Android-hakemiston Java on puretusta APK:sta, ja dekompilaattori merkitsee epävarmat kohdat. Alkuperäinen natiivisilta, allekirjoitusavain ja Androidin alkuperäinen käännösympäristö tarvittaisiin saman kehitysversion kääntämiseen ja allekirjoittamiseen palautetusta lähdekoodista.

## Asennuspaketit

Alkuperäiset paketit saat komennolla `python3 paketit/palauta.py all --output julkaisut`. Käytä `android` tai `windows`, jos tarvitset vain toisen. Katso [palautusohje](paketit/README.md).

## Testaus

Windows-prototyypin asennuspaketin ohje on [LUE-MINUT.txt](windows/LUE-MINUT.txt). C#-projektin viittaukset odottavat paketin DLL-tiedostoja ja paikallista puhemallia Windows-kansiossa. Windows-versio käyttää .NET Framework 4.8:aa, joka on Windowsin osa: tietoturvakorjaukset tulevat Windows Updatesta, eikä ohjelma käytä verkkoa.

Safari-version voi avata HTTPS-palvelimella. Laita `safari/` palvelimen juureen ja avaa `index.html`. Mikrofonitesti edellyttää selaimelta puheentunnistustukea ja lupaa mikrofonin käyttöön. Safari-versio on selainprototyyppi, ja iOS-kokeilun lähdepalvelimen asetukset ovat sen omassa repossa.

## Muistilaput

[Uusimmassa Android-luonnoksessa](design/mobiili/03-napautettava-paneeli.png) voi liittää kaikki pointit kerralla, yksi per rivi. Kelluva paneeli näyttää nykyisen ja kolme seuraavaa kohtaa. Napautus vie eteenpäin, pyyhkäisy oikealle palaa edelliseen ja pyyhkäisy alas sulkee paneelin. Puheen mukaan vaihtamista suunniteltiin muistilappuihin, mutta sitä ei toteutettu tässä luonnoksessa.
