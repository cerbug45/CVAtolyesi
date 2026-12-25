# Yayın listesi (v1.8)
## 1. Bilgilerini doldur
- `python store/doldur.py "Ad Soyad" e-posta gizlilik-adresi tarih`
- store/privacy.html dosyasını o adreste yayınla (GitHub Pages yeterli).
- app-ads.txt dosyasını, mağaza kaydındaki geliştirici web sitesinin kök dizinine koy.
## 2. İmzala ve derle
- Anahtar: `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000`
- keystore.properties.ornek dosyasını keystore.properties adıyla kopyala, doldur. Anahtarı ve şifreyi yedekle.
- `./gradlew bundleRelease` (gradlew yoksa Android Studio: Build > Generate Signed App Bundle)
- Hedef API 36 olmalı (31 Ağustos 2026 şartı; projede ayarlı).
## 3. Play Console
- Geliştirici kimlik doğrulamasını tamamla.
- Gizlilik politikası adresi, iletişim e-postası.
- Reklam içerir: Evet. Reklam kimliği: Evet (reklam, analiz, dolandırıcılık önleme).
- Uygulama erişimi: kısıtlama yok. Hedef kitle: 18+. İçerik derecelendirme anketi.
- Haber, sağlık, finans, resmi kurum beyanları: uygulama bunlardan değil.
- Kategori: İş (Business).
- Uygulama içi ürün: premium_lifetime (tek seferlik), etkinleştir.
## 4. Veri güvenliği (AdMob beyanına dayalı; Console'da doğrula)
- Toplanan ve paylaşılan: yaklaşık konum, cihaz veya diğer kimlikler, uygulama etkileşimleri, tanılama.
- Amaç: reklam, analiz, dolandırıcılık önleme. Aktarımda şifreli: Evet. Hesap oluşturma: yok.
- CV içeriği geliştiriciye gönderilmez.
## 5. Test ve yayın
- AdMob'da GDPR onay mesajını yayınla.
- 13 Kasım 2023 sonrası açılan kişisel hesap: en az 12 test kullanıcısı, kesintisiz 14 gün kapalı test.
- Gerçek cihazda: etiket ekleme/silme, geri al, PDF, yedekleme, satın alma, reklamlar. Ön yayın raporunu incele.
- Sürüm notları: surum-notlari-1.8.txt
