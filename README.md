# IPTV Oynatıcı (Android)

M3U listesi okuyan, kanalları oynatan ve OpenSubtitles'tan altyazı indirip videoya ekleyen Android uygulaması.
Kotlin + Jetpack Compose + Media3 (ExoPlayer).

## Derleme
1. Android Studio'da (Ladybug veya yeni) `IPTVPlayer` klasörünü açın, Gradle sync'i bekleyin.
2. Telefonu USB ile bağlayıp **Run** deyin ya da `Build > Build APK(s)` ile APK üretin.

## Kullanım
1. İlk açılışta M3U bağlantınızı yapıştırın veya telefondan `.m3u` dosyası seçin. Liste cihazda saklanır.
2. Üstteki kutudan kanal/film arayın, gruplara göre filtreleyin, dokunup oynatın.
3. **Ayarlar**'a https://www.opensubtitles.com adresinden aldığınız API anahtarını, kullanıcı adını ve şifreyi girin.
4. Oynatırken **Altyazı** düğmesine basın. Başlık otomatik temizlenip aranır; dilini (tr, en…) değiştirebilirsiniz. Sonuca dokununca indirilir ve videoya eklenir, oynatma konumu korunur.

## Notlar
- Altyazı arama için API anahtarı yeterli, indirme için hesap girişi gerekir. Ücretsiz hesapların günlük indirme kotası vardır.
- Altyazı en çok film/dizi (VOD) kayıtlarında işe yarar. Canlı TV kanallarında zaman akışı farklı olduğundan altyazı eşleşmez.
- UTF-8 olmayan eski Türkçe altyazılar otomatik olarak UTF-8'e çevrilir.
- HTTP (şifresiz) yayın adresleri için cleartext trafiğe izin verilmiştir.

## Dosyalar
- `M3uParser.kt`: `#EXTINF` (group-title, tvg-logo) ayrıştırıcı
- `OpenSubtitlesClient.kt`: arama, giriş, indirme, karakter kodlaması düzeltme
- `MainActivity.kt`: arayüz, oynatıcı, altyazı penceresi
- `Storage.kt`: ayarlar ve liste önbelleği
