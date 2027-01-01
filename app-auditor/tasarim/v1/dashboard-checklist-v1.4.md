# MASWE Auditor v1.4 incelemesi

1 Ocak 2027 · Product Design Studio 1.2.0 · [Stüdyoyu aç](../MASWE-Auditor.html) · [Android görselleri](../evidence/v1.4/android/index.html)

## Sonuç

| Kontrol | Durum | Kanıt ve kapsam |
| --- | --- | --- |
| Başlangıç kopyası | PASS | [v1.3 arşivindeki](../versions/1.3/baseline.zip) 155 dosyanın özeti [başlangıç listesiyle](../versions/1.3/sources.json) eşleşti. Önceki dört sürüm ayrı HTML olarak açılıyor. |
| Modüller ve diller | PASS | [Kaynak denetimi](../evidence/v1.4/build.log) arşiv, inceleme ve rapor için ayrı ayrı, ardından proje genelinde çalıştı. 14 görünüm, iki dil, 219 anahtar ve 65 eski metin eşlemesi var. |
| Dashboard | PASS | [Merkezi denetim](../evidence/v1.4/dashboard-audit.json) altı modu yedi pencere boyutunda açtı. [İlk tur](../evidence/v1.4/screenshots/) ve [release turu](../evidence/v1.4/release-screenshots/) ayrı ayrı 21 görüntü içeriyor. |
| Projeye özel etkileşimler | PASS | [Tarayıcı testi](verify-dashboard.cjs) arama, durum seçimi, favori, profil, yazı ölçeği, tema, bağlantı, sıfırlama, tam ekran, sürümler, dışa aktarma ve görsel karşılaştırmayı sınadı. [Sonuç](../evidence/v1.4/dashboard-tests.json) |
| Dil ve form | PASS | [50 kontrol](../evidence/v1.4/language/checks.json) 320 ve 1440 pikselde seçiciye erişimi, klavyeyi, TR ve EN geçişlerini, açık pencereyi ve form alanlarını kapsıyor. Android ve HTML dil listeleri derleme sırasında karşılaştırılıyor. |
| Yolculuklar | PASS | [12 senaryo](../evidence/v1.4/journeys.json) içinde yeniden deneme, iptal, taslağa dönüş, uzun metin, filtre ve veri silme var. [Gözlenen geçişler](../evidence/v1.4/events.json) 92 ürün durumu ve 26 çıkış ile 118 düğüm, 723 geçiş ve 762 gözlem içeriyor. |
| Yerleşim ve kontrast | PASS | [Derleme günlüğü](../evidence/v1.4/recheck.log) 552 yerleşimde sıfır yatay taşma ve sıfır betik hatası bildirdi. 280 metin çiftinde en düşük kontrast 4,79 oldu. |
| Mobil tasarımın korunması | PASS | [v1.3 ile karşılaştırma](../evidence/v1.4/visual-regression.json) aynı profil ve veriyle oluşturulan 92 PNG'nin tamamının SHA-256 değerini doğruladı. [10 ZIP paketi](../exports/v1.4/MASWE-Auditor/MASWE-v1.4-packages.zip) |
| Yerel HTML release | PASS | [Release denetimi](../evidence/v1.4/release.json) ve yeniden derleme geçti. Aday, dağıtılan HTML ve [sürüm kaydı](../versions/1.4/version.json) aynı SHA-256 değerine sahip. |
| Android derlemesi | PASS | [Debug APK ve 24 birim testi](../evidence/v1.4/android-build.json) içinde atlanan ya da başarısız test yok. |
| Android cihaz testi | PASS | [Tam cihaz turu](../evidence/v1.4/instrumentation.json) 56 test, sıfır hata ve sıfır atlama ile tamamlandı. ADB akışı 33. testten sonra kesildi. Aynı süreçte kalan sonuçlar ve toplam sayı [TestRunner günlüğünden](../evidence/v1.4/test-runner.log) doğrulandı. |
| Son onay penceresi | PASS | [Tam koşumdan](../evidence/v1.4/android-build-full-run.json) sonra kapsam değiştirme uyarısı güncellendi. Son APK üzerinde kapsam değiştirme, sıfırlama ve silme testleri geçti. S06, S33, S34, S71–S76 ve S85 çekimleri yenilendi. Diğer 82 çekim tam koşumdan geliyor. |
| Karşılaştırma sayfası | PASS | [Tarayıcı testi](../evidence/v1.4/android/viewer-test.json) 92 duruma ait 276 görseli açtı. Senaryo, prototip bağlantısı, gezinme ve dar görünüm denetlendi. |
| Android piksel eşitliği | FAIL | [Ham karşılaştırmada](../evidence/v1.4/android/report.json) aynı boyutta 92 çift var. Piksel düzeyinde eşleşen çift yok. Android görsel kabulü açık. |
| Uzak CI | BLOCKED | [Android CI](../../../.github/workflows/android_ci.yml) doğrulama işini içeriyor. Uzak iş çalıştırılmadı. Merkezi arşiv için PDS_ARCHIVE_URL ve PDS_ARCHIVE_SHA256 depo değişkenleri gerekiyor. Eksik paket veya uyuşmayan özet işi durdurur. |
| Yerel iOS uygulaması | N/A | Bu tur Android uygulamasını ve HTML içindeki platform önizlemelerini kapsıyor. |

## Değişiklikler ve tekrar deneme

- Üst çubuktan dil, sürüm ve dışa aktarma araçlarına erişiliyor. Dar görünümde ekran dizini ve özellikler paneli ayrı açılıyor. Escape odağı açan denetime döndürüyor. [Geniş ekran](../evidence/v1.4/screenshots/1440.png) ve [dar ekran](../evidence/v1.4/screenshots/390.png)
- Dil değişikliğini yeni denetim formunda iki alanı da doldurarak deneyin. [Türkçe](../evidence/v1.4/language/320-form-tr.png) ve [İngilizce](../evidence/v1.4/language/320-form-en.png) görünümlerinde aynı veriler kalır. Eski senaryo açıklamalarının, marka kitinin ve paket bilgilerinin bazı bölümleri Türkçe kalır.
- Android arşivinde, formunda ve özetinde dil tercihi var. Android 13 ve sonrasında sistemin uygulama dili kullanılıyor. Eski Android sürümleri için yerel tercih yolu eklendi. API 33 öncesi cihaz doğrulaması yapılmadı.
- Özet ekranı taslaklara, açık konulara ve eksik kanıtlara geri dönüş sunuyor. Planlanan alanlar salt okunur. S77–S79 örneğinde v1.3 ile aynı dağılım kullanılıyor. 78 konudan 46'sı sonuçlanmış, 32'si açık. Her alanda bir bulgu var. Filtre testi önceki altı bulgu beklentisini bu örneğe göre güncelliyor.
- Kapsam değişikliğinde bekleyen seçimin erken temizlenmesi giderildi. [S33 onayı](../evidence/v1.4/android/side-by-side/S33.png) etkilenen yanıt, ek ve taslak sayılarını veriyor. Test, silme eyleminin etkinliğini ve yeni uyarı başlığını denetliyor. Arşiv okuma ve denetim oluşturma hataları ekranda açıklanıyor. Kaydetme başarısız olduğunda form değerleri korunuyor. Yükleme durumu için pencere, S04 ve S09 için sayfa çekimi kullanılıyor.
- Silme, sıfırlama ve dışa aktarma öncesi etki özeti gösteriliyor. Android gerçek belge seçicisini kullanıyor. HTML prototipi seçici sonucunu canlandırıyor.

## Karşılaştırma yöntemi

Yalnızca bu çalışma için açılan boş Android emülatöründe API 36, arm64, 480 dpi ve 1179 × 2556 piksel profili kullanıldı. Uygulama kimliği `com.hasantuncay.mobsec.auditor`. [Karşılaştırma betiği](compare-device.py) v1.3 referanslarını doğrular, aynı durum kodlu Compose çekimini bulur ve kırpma, kaydırma, maskeleme veya yeniden boyutlandırma uygulamadan farkı hesaplar. Pencerelerde Compose uygulama ve diyalog katmanları karartmayla birleştirilir. İşletim sistemi üst katmanları çekime dahil değildir.

Stüdyodaki örnek tarihler, kayıtlar, ekler ve kaydırma konumları cihazdaki her örnekle aynı olmadığı için durum kimliği tek başına görsel eşdeğerlik kanıtı sayılmadı. Sistem boşlukları, yazı çizimi, form etiketleri, bazı pencere ve hata akışları da farklı. Her karşılaştırma ayrı incelemeye açık tutuldu. [Denetim özeti](../evidence/v1.4/android/S14-comparison.png) · [Form](../evidence/v1.4/android/S10-comparison.png) · [Sonuç](../evidence/v1.4/android/S88-comparison.png) · [Dil seçimi](../evidence/v1.4/android/S92-comparison.png)

Yeniden çalıştırma komutları [proje kılavuzunda](../README.md). [Kaynak özetleri](../evidence/v1.4/sources.json) kullanılan denetim betiklerini de kapsar.
