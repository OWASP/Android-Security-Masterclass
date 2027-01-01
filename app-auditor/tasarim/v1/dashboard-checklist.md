# MASWE Auditor v1.5 · Dashboard ve yerelleştirme

[Stüdyoyu aç](../MASWE-Auditor.html) · [İngilizce S77](../MASWE-Auditor.html?locale=en#scale/0) · [Türkçe S77](../MASWE-Auditor.html?locale=tr#scale/0) · [v1.4 incelemesi](dashboard-checklist-v1.4.md)

## Neyi düzelttik?

Denetçi ve tasarımcı aynı durumun adını, yönergesini ve sonucunu seçilen dilde takip edebilmeli. v1.4 sürümünde telefon İngilizceye geçerken ekran ağacı, durum seçimi, palet ve tasarım notu Türkçe kalıyordu. Eski dil testi seçiciyi ve örnek formu doğruluyor, panel metinlerini karşılaştırmıyordu.

[Önce](../evidence/v1.5/localization/MASWE-Auditor-v1.4-S77.png) · [Sonra](../evidence/v1.5/localization/MASWE-Auditor-S77.png) · [Aynı rotada okunan metinler](../evidence/v1.5/localization/S77.json)

- Ekran başlıkları kendi özellik kataloğundaki `titleKey` alanından geliyor. [Dil servisi](src/i18n/index.js) durum kimliği, palet kodu ve akış kimliğiyle [Türkçe](src/i18n/studio-tr.json) ve [İngilizce](src/i18n/studio-en.json) stüdyo metinlerini çözüyor.
- Dashboard için [ortak paneller](src/app/dashboard/shell.js), [ekran ve senaryo tarayıcısı](src/app/dashboard/explorer.js), [akışlar](src/app/dashboard/journeys.js) ve [karşılaştırma](src/app/dashboard/comparison.js) ayrı modüllere alındı. [Yükleme sırası](src/app/source-manifest.json) tek kaynaktan yönetiliyor.
- Örnek notlar dil değişiminde çevriliyor. Kullanıcının düzenlediği notlar, hedefler ve denetçi adları yazıldığı gibi kalıyor. Sıfırlama seçili dili koruyor.
- Açık pencere, seçimler ve hata mesajları dil değişiminde korunuyor. Akışlara geri dönünce sorgu, filtre ve liste konumu geri geliyor. Dar görünümde dil seçiciye iki yan panelden de erişilebiliyor. Escape veya panel dışına dokunma, odağı paneli açan düğmeye döndürüyor.
- Dışa aktarmada dil değişince seçili kayıtlar, açık gruplar, paket boyutu ve cihaz ayarları korunuyor. Paket hazırlanırken ikinci indirme engelleniyor. PNG, başlık, eylem, beklenen sonuç ve açıklamalar aynı dilde üretiliyor.

## Doğrulama

| Kapsam | Sonuç | Kanıt |
| --- | --- | --- |
| Başlangıç kopyası | PASS | [119 dosya](../versions/1.4/sources.json) ve [arşiv](../versions/1.4/baseline.zip) orijinal özetlerle kontrol edildi. |
| Product Design Studio 1.2.0 | PASS | [Üç özellik ve proje](../evidence/v1.5/build.log) için 14 ekran, 43 modül, 219 semantik anahtar ve 65 eski kaynak eşlemesi. Stüdyo metinleri ilave 415 anahtar içeriyor. |
| Görünen metinler | PASS | [İki dilde ayrı ayrı](../evidence/v1.5/localization/checks.json) 14 ekran, 92 durum, 92 senaryo notu, 7 palet ve 92 dışa aktarma satırı. [Dil seçici için 50 kontrol](../evidence/v1.5/language/checks.json) |
| UI ve erişim | PASS | [Merkezi tarayıcı denetimi](../evidence/v1.5/dashboard-audit.json) yedi boyut ve altı modda çalıştı. [Projeye özel denetim](../evidence/v1.5/dashboard-tests.json) ve [ek yerelleştirme testi](verify-studio-copy.cjs) geçiyor. |
| Form ve kurtarma | PASS | [12 yolculuk](../evidence/v1.5/journeys.json) ile kayıt hatası, taslağa dönüş, kapsam değişikliği, iptal, arama, eksik kanıt, sıfırlama ve silme sınandı. [Açık pencere TR](../evidence/v1.5/localization/modal-tr.png) · [EN](../evidence/v1.5/localization/modal-en.png) |
| Dar ekran | PASS | [Ekran dizini](../evidence/v1.5/localization/narrow-index-en.png) ve [ayar paneli](../evidence/v1.5/localization/narrow-inspector-en.png) açıkken dil geçişi ve klavye odağı doğrulandı. |
| Görsel koruma | PASS | [92 Türkçe PNG](../evidence/v1.5/visual-regression.json) onaylı v1.3 mobil referanslarıyla aynı SHA-256 değerine sahip. |
| ZIP teslimi | PASS | [TR](../evidence/v1.5/exports.json) ve [EN](../evidence/v1.5/exports-en.json) için 10'ar ZIP ve 92'şer görsel. İngilizce paketlerde durum, etiket, senaryo ve dil değerleri doğrulandı. |
| Geçişler ve release | PASS | [Olay kaydı](../evidence/v1.5/events.json), [release raporu](../evidence/v1.5/release.json) ve [dağıtım özeti](../versions/1.5/version.json) |
| Fiziksel cihaz ve Android APK | N/A | Bu sürüm HTML stüdyosunu kapsıyor. [Önceki Android karşılaştırması](../evidence/v1.4/android/index.html) kendi sürümüne ait. |
| GitHub Actions | BLOCKED | Yerel derleme ile aynı kontroller iş akışına bağlı. Uzak çalışma yapılmadı. Merkezi ZIP adresi ve özeti depo yapılandırmasına bağlı. |

## Kapsam sınırı

Tarihsel HTML sürümleri özgün içeriklerini koruyor. Teknik kodlar, uygulama adları, örnek hedef adları, kişi adları ve kullanıcının girdiği veriler çevrilmez. Dil katalogları ve tarayıcı çıktıları denetlendi. Bağımsız çevirmen incelemesi yapılmadı.
