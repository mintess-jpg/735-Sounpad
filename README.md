<p align="center">
  <img src="app/src/main/res/drawable-nodpi/logo.png" width="124" alt="735 Sounpad">
</p>

<h1 align="center">735 Sounpad</h1>

<p align="center">Changan avtomobillərinin Android multimedia ekranı üçün səs paneli</p>
## 735 Sounpad 2.0 və 735 Share 1.0

Android avtomobil ekranına yalnız Sounpad, Android telefona yalnız Share quraşdırılır. İlk qoşulmanı parkda et.

1. Cihazları eyni yerli Wi-Fi şəbəkəsinə qoş. Sounpad → Telefon → 735 Share · Qəbul funksiyasını aktivləşdir.
2. Telefonu qoş · Yeni kod seç. QR kodu telefonun kamerası ilə oxut. Kamera tətbiqi açmırsa Share-də IP, 12 işarəli cihaz ID və altırəqəmli kodu daxil et. Qoşulmanı təsdiqlə. Kod 3 dəqiqəlikdir.
3. Sounpad açıq, qəbul aktiv olarkən Qalereya → Paylaş → 735 Share seç. Göndəriş bitənə qədər Share ekranını açıq saxla. Web Remote tələb edilmir.
4. Səs WAV kimi saxlanır, avtomatik oxudulmur. Yalnız cihazın dekoderinin dəstəklədiyi mono və stereo audio/video faylları göndərilir. Giriş faylı və çıxış WAV üçün ayrı-ayrılıqda 250 MiB həddi var. Sosial şəbəkə linkləri dəstəklənmir.

Bir telefon yadda qalır. Yeni qoşulma köhnə telefonun icazəsini əvəzləyir. Şəbəkə ünvanı dəyişdikdə mDNS ilə yenidən axtarılır. Şəbəkə cihazları bir-birindən təcrid edirsə əlaqə qurulmur. Telefon bölməsində icazəni ləğv etmək mümkündür.

### İdarəetmə

- Səslər → Paketlər bölməsində iki yerli paket və altı siqnal var.
- Düzəlt rejimində düyməyə toxunaraq ad, rəng, ikon və səs aralığını seç. Kəsilən hissə ayrıca WAV kimi saxlanır. Sıralamaq üçün düyməni basılı saxlayıb sürüklə.
- Mikser bölməsində basılı saxlayaraq oxutma, Sound Check, dörd rəng mövzusu və üzən pult var. Sound Check orta kvadratik səviyyəyə görə avtomatik düzəliş edir. Üzən pult üçün digər tətbiqlər üzərində göstərmə icazəsi lazımdır. Pult əvvəlcə favoritlərdən olmaqla ilk üç səsi göstərir.
- Hər iki tətbiqi yığmaq üçün JDK 17, SDK 34 və Gradle 8.7 ilə gradle assembleDebug əmrini icra et. APK-lar app və share modullarının build/outputs/apk/debug qovluqlarındadır.

## Brauzerlə qoşulma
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
- 2.0 sınaq açarı ilə imzalanıb. 1.3.1 ilə eyni imzanı daşıyır. Köhnə FiFa quraşdırmalarından səslər avtomatik köçürülmür.
- GitHub Actions hər təmiz mühitdə ayrıca sınaq açarı yarada bilər. Yeniləmələr üçün eyni imzalı APK-lardan istifadə et.

## Lokal yığma

JDK 17, Gradle 8.7 və Android SDK 34 quraşdırılmış mühitdə layihənin kök qovluğunda bu əmri işə sal.

```sh
gradle assembleDebug
```

APK `app/build/outputs/apk/debug/app-debug.apk` yolunda yaranır. Əsas Android kodu [Kotlin qovluğundadır](app/src/main/java/az/mintess/soundpad735). Telefon pultu [remote.html](app/src/main/assets/remote.html) faylındadır.

