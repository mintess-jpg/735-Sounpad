<p align="center">
  <img src="app/src/main/res/drawable-nodpi/logo.png" width="124" alt="735 Sounpad">
</p>

<h1 align="center">735 Sounpad</h1>

<p align="center">Changan avtomobillərinin Android multimedia ekranı üçün səs paneli</p>
<p align="center"><a href="https://github.com/mintess-jpg/735-Sounpad/releases/download/v1.3.1/735-Sounpad-1.3.1.apk"><b>1.3.1 APK-nı endir</b></a>　·　<a href="https://github.com/mintess-jpg/735-Sounpad/releases">Buraxılışlar</a></p>

## İlk istifadə

1. Avtomobili park et. Multimedia ekranında tətbiqi aç və səsi aşağı səviyyəyə gətir.
2. Telefonu və multimedia sistemini eyni etibarlı Wi-Fi şəbəkəsinə qoş.
3. **Telefon** bölməsində **Web Remote** funksiyasını aktiv et. Telefonun kamerası ilə QR kodu oxut və ya ekrandakı ünvanı brauzerdə açıb altırəqəmli PIN-i daxil et.
4. Bir və ya bir neçə fayl seç. AAC səsli MP4 və MOV videolarından səs avtomatik çıxarılır. Hər fayl üçün hədd 250 MiB-dir.
5. **Səslər** bölməsində oxutmaq üçün düyməyə, favoritə əlavə etmək üçün ulduza toxun. **STOP ALL** oxutmanı dayandırır.

Pult lokal HTTP bağlantısından istifadə edir. İşi bitirdikdə onu söndür.

## Səs və çıxış

**Mikser** bölməsində çıxış cihazını, səs rejimini, təkrarı və Smart Boost səviyyəsini seç. Smart Boost zəif hissələri gücləndirir və pikləri məhdudlaşdırır. Xırıltı eşidirsənsə gücləndirməni azalt.

Tətbiq hər açılışda **ALARM** rejimi ilə başlayır. Səsin xarici dinamikə yönləndirilməsi avtomobilin modelindən və proqram təminatından asılıdır. Zavodun piyada xəbərdarlıq sistemini aktiv saxla.

## Quraşdırma

- Android 7.0 və daha yeni versiyalar. Paket adı `az.mintess.soundpad735`.
- 1.3.1 sınaq açarı ilə imzalanıb. 1.3 ilə eyni imzanı daşıyır. Köhnə FiFa quraşdırmalarından səslər avtomatik köçürülmür.
- GitHub Actions hər təmiz mühitdə ayrıca sınaq açarı yarada bilər. Yeniləmələr üçün eyni imzalı APK-lardan istifadə et.

## Lokal yığma

JDK 17, Gradle 8.7 və Android SDK 34 quraşdırılmış mühitdə layihənin kök qovluğunda bu əmri işə sal.

```sh
gradle assembleDebug
```

APK `app/build/outputs/apk/debug/app-debug.apk` yolunda yaranır. Əsas Android kodu [Kotlin qovluğundadır](app/src/main/java/az/mintess/soundpad735). Telefon pultu [remote.html](app/src/main/assets/remote.html) faylındadır.
