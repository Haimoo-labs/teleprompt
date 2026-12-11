# Alkuperäiset asennuspaketit

Aja repon juuresta Python 3:lla:

```sh
python3 paketit/palauta.py all --output julkaisut
```

Voit valita myös pelkän `android`- tai `windows`-paketin. Komento lataa yhteisen Whisper Small Q5_1 -mallin noin 190 Mt:n tiedostona ja tarkistaa sen SHA-256-tiivisteen. Jos malli on jo koneella, anna sen polku valitsimella `--model`.

- Android palautuu tiedostoksi `Kameraprompti-Android-0.6.apk` alkuperäisellä allekirjoituksella.
- Windows palautuu tiedostoksi `Kameraprompti-Windows-x64.zip`. Windows-paketti edellyttää raakaa DEFLATE-pakkausta, joka vastaa alkuperäistä zlib-tulostetta. Skripti tarkistaa molemmat paketit ennen niiden tallentamista.

Molemmat palautukset testattiin Linuxissa vertaamalla lopputulosta alkuperäisiin tiedostoihin tavu tavulta.
