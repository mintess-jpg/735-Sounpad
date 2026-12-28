[English](README.md) · [Azərbaycanca](README.az.md) · [Русский](README.ru.md) · [Dəyişikliklər](CHANGELOG.az.md)

<img src="app/src/main/res/drawable-nodpi/logo.png" width="108" alt="735 Sounpad">

# 735 Sounpad

Avtomobil üçün Android səs paneli və telefon üçün əlavə Android tətbiqi.

## Quraşdırma

- Avtomobil · [735 Sounpad 2.0.3 APK](https://github.com/mintess-jpg/735-Sounpad/releases/download/v2.0.3/735-Sounpad-2.0.3.apk)
- Telefon · [735 Share 1.2.1 APK](https://github.com/mintess-jpg/735-Sounpad/releases/download/v2.0.2-share.1.2.1/735-Share-1.2.1.apk)

Android 7 və daha yeni versiyalar. Maşına yalnız Sounpad quraşdır. Share məcburi deyil. Sınaq APK-ları əvvəlki lokal versiyalarla eyni açarlarla imzalanıb. Yeniləmə üçün paket və imza eyni olmalıdır. Əvvəlki APK-nı 735 Connect vasitəsilə yenidən imzalamısansa, eyni açardan istifadə et.

## Share olmadan göndər

Parkda hər iki cihazı eyni etibarlı Wi-Fi şəbəkəsinə qoş. Sounpad-da **Telefon → Web Remote** bölməsini aç, brauzer QR kodunu oxut və ya ünvanla PIN-i daxil et. Audio və ya AAC səsli MP4/MOV yüklə. Web Remote lokal HTTP ilə işləyir. İşin bitdikdə söndür.

## 735 Share ilə bir dəfə qoşul

**Telefon → 735 Share** qəbulunu aktivləşdir və yeni kod al. Telefonda Share-i aç, **QR kodu oxut** düyməsinə toxun, kameraya icazə ver və Share kodunu oxut. Məlumatları yoxla və **Maşına qoşul** seç. Alternativ olaraq **Əl ilə daxil et** düyməsinə toxun və IP ünvanını, 12 işarəli ID-ni və altırəqəmli kodu daxil et. Kod üç dəqiqə qüvvədədir. Yeni qoşulma əvvəlki telefonu əvəz edir. İcazəni Telefon bölməsində ləğv et.

Eyni şəbəkədə Sounpad açıq, qəbul aktiv olsun. Qalereya → Fayl seç → Paylaş → 735 Share. Telefon dəstəklənən mono və stereo faylları WAV-a çevirir və TLS ilə göndərir. Səs oxudulmadan saxlanır. Linklər dəstəklənmir. Hər giriş faylı və WAV üçün hədd 250 MiB-dir. Ünvan dəyişəndə mDNS ilə axtarış aparılır. Şəbəkə cihazları təcrid edərsə əlaqə alınmaya bilər.

## İdarəetmə

Oxutmaq və ya dayandırmaq üçün düyməyə toxun. Ulduzla favorit seç. Düzəlt rejimində ad, rəng, ikon seçmək və ya səsi kəsib ayrıca saxlamaq üçün toxun. Sıralamaq üçün basılı saxla və sürüklə. İki paketdə altı siqnal var.

Mikserdə Smart Boost, Sound Check, basılı saxlayaraq oxutma, təkrar, çıxış, dörd tema və favoritlərə üstünlük verən üç düyməlik üzən pult var. Üzən pult üçün icazə lazımdır. Aşağı səslə başla. Başlanğıc rejimi ALARM-dır. Xarici dinamikə yönləndirmə avtomobildən asılıdır. Zavodun piyada xəbərdarlıq sistemini aktiv saxla.

Hər iki tətbiq əvvəlcə sistem dilini seçir. Dəstəklənməyən dillərdə ingilis dili açılır. EN/AZ/RU seçimi Mikserdə və Share ana ekranındadır.

## Yığma

JDK 17, Android SDK 34 və Gradle 8.7 ilə layihənin kökündə bu əmri icra et.

    gradle assembleDebug

- app/build/outputs/apk/debug/app-debug.apk
- share/build/outputs/apk/debug/share-debug.apk

CI fərqli sınaq açarı ilə imzalaya bilər. Buraxılışdan əvvəl dəyişən hər tətbiqin versionCode dəyərini artır.
