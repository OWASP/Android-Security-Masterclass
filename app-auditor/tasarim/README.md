# MASWE Auditor · Design Studio v1.5

[Stüdyoyu aç](MASWE-Auditor.html) · [Akışlar](MASWE-Auditor.html#flows) · [Dışa aktar](MASWE-Auditor.html#export) · [İngilizce S77](MASWE-Auditor.html?locale=en#scale/0) · [Önceki v1.4](MASWE-Auditor-v1.4.html) · [Orijinal v1.3](MASWE-Auditor-v1.3.html)

## İnceleme

- **Prototip** içinde solda ekran, durum adı veya S koduyla arayın. Sağdan cihaz genişliğini, metin ölçeğini, paleti ve örnek durumu seçin. Üstteki dil seçimi formu, açık pencereyi ve etkin ekranı korur.
- **Ekranlar** bölümünden birden fazla durum seçip dışa aktarın. Favoriler tarayıcı profiline özeldir.
- **Akışlar** bir yolculuğun girişini açar. **Senaryolar** hedef eylemi ve beklenen sonucu gösterir. Telefon içindeki gerçek kontrollerden ilerleyin. Hata denemek için sağ panelden bir sonraki yazma işlemini başarısız kılın.
- **Tasarım sistemi** marka kiti ile bileşenleri bir araya getirir. **Karşılaştır** aynı çözünürlükte iki yerel PNG'yi yan yana, bindirmeli, sürgülü veya fark haritası olarak gösterir.
- Üstteki sürüm menüsü eski HTML arşivlerine gider. Tarayıcıdaki yerel kayıt örnek rotayı ve profili saklar. Girilen notların taşınabilir bir kopyasını oluşturmaz. Dışa aktarımda eski sürümleri açabilmek için arşiv HTML dosyalarını aynı dizinde tutun.

## Kanıtlar

[Taşınabilir HTML arşivi](evidence/v1.5/MASWE-Auditor-v1.5-studio.zip) · [Kontrol listesi](v1/dashboard-checklist.md) · [Dashboard standardı](v1/dashboard-standard.md) · [Ekran dizini](v1/screen-index.md) · [Kaynaklar](v1/sources.json)

[Tarayıcı denetimi](evidence/v1.5/dashboard-audit.json) · [Release](evidence/v1.5/release.json) · [Dil kontrolleri](evidence/v1.5/language/checks.json) · [Etkileşimler](evidence/v1.5/events.json) · [Görsel regresyon](evidence/v1.5/visual-regression.json)

[Görünen metin testleri](evidence/v1.5/localization/checks.json) · [S77 karşılaştırması](evidence/v1.5/localization/S77.json)

[Android v1.4 debug derlemesi](evidence/v1.4/android-build.json) · [Cihaz testleri](evidence/v1.4/instrumentation.json) · [Android karşılaştırması](evidence/v1.4/android/index.html) · [92 durumun görünümü](evidence/v1.5/index.png) · [İngilizce ZIP paketleri](exports/v1.5/English/MASWE-v1.5-packages.zip) · [Türkçe ZIP paketleri](exports/v1.5/MASWE-Auditor/MASWE-v1.5-packages.zip)

## Yerelleştirme ve dashboard modülleri

`src/i18n/index.js` seçilen dili, ekran başlıklarını ve örnek verileri birlikte günceller. Mobil metinler `catalogs/<dil>` altında, dashboard ve dışa aktarma metinleri `studio-tr.json` ve `studio-en.json` içinde tutulur. Şablonun adı geçmişten gelen `export.tr.html` olsa da tüm görünür metinler etkin katalogdan alınır. Yeni bir durum eklediğinizde iki stüdyo kataloğunda da aynı kimlik için `label`, `action` ve `expectedState` gereklidir. Kullanıcı metinleri çevrilmez.

`src/app/dashboard` içindeki `shell.js` panelleri, `explorer.js` ekranları ve senaryoları, `journeys.js` akışları, `comparison.js` karşılaştırmayı yönetir. `workspace.js` bu araçların ortak durumunu ve eylemlerini tutar. `verify-studio-copy.cjs` ve `verify-packages.py` her tam derlemede iki dildeki ekran ve paket içeriklerini sınar.

## Derleme

Düzenlenebilir kaynaklar `v1/src` altında bulunur. `app/source-manifest.json` yükleme sırasını, `app/screen-registry.json` ekran sahiplerini, `i18n/locales.json` önizleme dillerini belirler. Üç özellik `features/archive`, `features/review` ve `features/report` altında yer alır. Ortak bileşenler ve stiller `core`, kabuk ve stüdyo araçları `app/workspace.js` ve `app/studio.js` içindedir. Android uygulaması işletim sistemiyle uyumlu dil listesini `res/xml/locales_config.xml` üzerinden okur.

Proje kökünden Node 24, Playwright, Python 3.10+, Pillow ve Product Design Studio 1.2.0 veya üzeri ile çalıştırın. Varsayılan denetim aracı `~/.codex/skills/product-design-studio/scripts/audit.py`. Farklı kurulumda `STUDIO_AUDIT` değerini bu betiğin mutlak yoluna ayarlayın. Playwright geçici dizindeki testlere de erişilebilir olmalı. `NODE_PATH` ile modül dizini, `CHROME_BIN` ile tarayıcı çalıştırılabilir dosyası, `PYTHON` ile Pillow kurulu yorumlayıcı seçilebilir.

```sh
node app-auditor/tasarim/v1/release-check.mjs
node app-auditor/tasarim/v1/new-version.mjs 1.6
```

İlk komut teslim dosyalarını değiştirmeden yeniden derler ve denetler. İkincisi sonraki sürümü üretir. Her ikisi de geçici bir adayda üç özellik denetimi, kaynak denetimi, gerçek tarayıcı, dil, yolculuk, paket ve graf kontrolleri ile son release denetimini zorunlu kılar. Beklenmedik PNG değişiminde üretim durur. Onaylı referansı değiştirmeden önce farkları ayrıca inceleyin.

GitHub Actions içindeki `verify_auditor_studio` işi merkezi paketin kökünde `SKILL.md`, `scripts` ve `assets` bulunan ZIP dağıtımını bekler. Depo değişkenleri `PDS_ARCHIVE_URL` ve `PDS_ARCHIVE_SHA256` HTTPS adresini ve doğrulanmış SHA-256 değerini sağlamalıdır. Paket yoksa kontrol başarısız olur. Yerel cihaz kayıtları, raporlar ve dışa aktarımlar Git kapsamının dışındadır.

## Android doğrulaması

```sh
./gradlew :app-auditor:testDebugUnitTest :app-auditor:assembleDebug :app-auditor:assembleDebugAndroidTest
```

Cihaz testleri yerel denetim dosyalarını temizler. Yalnızca bu iş için ayrılmış, boş bir emülatörde çalıştırın. `AndroidJUnitRunner` için `-e captureRun <klasör>` verilirse PNG'ler uygulamanın dış dosya alanında ilgili klasöre yazılır. Test bittiğinde alınan cihaz klasörünü şu komuta verin.

```sh
python3 app-auditor/tasarim/v1/compare-device.py CAPTURES app-auditor/tasarim/evidence/v1.4/android --reference V1_3_PACKAGES.zip
node app-auditor/tasarim/v1/verify-comparison.cjs 1.4
```

Karşılaştırma 1179 × 2556 pikselde, özgün boyutta ve maskesizdir. Ekran ID'si eşleşse de Android sistem boşlukları, cihazda kaydedilen gerçek örnekler ve diyaloglar farklı olabilir. Uygulama yerel arşiv ve gerçek dosya seçicisini kullanır. Stüdyo bunları örnek verilerle canlandırır.
