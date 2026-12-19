# Ezan Vakti (Android)

Konuma göre Diyanet vakitlerini alır, her vakitte ezan okur.
GitHub'a her `push`'ta APK otomatik derlenir. Uygulama açılınca yeni sürüm varsa "Güncelleme var" der ve kendini günceller.

## Bir kerelik kurulum

### 1. İmza anahtarı oluştur (çok önemli)
Güncellemenin eski sürümün üstüne kurulabilmesi için **her APK aynı anahtarla imzalanmalı**.
Bilgisayarında (Java veya Android Studio kurulu olmalı):

```
keytool -genkeypair -v -keystore release.jks -alias ezan -keyalg RSA -keysize 2048 -validity 10000
```

Sorulan şifreyi bir yere not et. `release.jks` dosyasını **kaybetme ve GitHub'a yükleme**.
Kaybedersen yeni sürümler eskisinin üstüne kurulmaz; uygulamayı silip yeniden kurmak gerekir.

Dosyayı base64 metne çevir:
- Windows (PowerShell): `[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks")) | Set-Clipboard`
- Mac: `base64 -i release.jks | pbcopy`
- Linux: `base64 -w0 release.jks`

### 2. GitHub Secrets ekle
Repo → **Settings → Secrets and variables → Actions → New repository secret**:

| Ad | Değer |
|---|---|
| `KEYSTORE_BASE64` | Yukarıdaki base64 metin |
| `KEYSTORE_PASSWORD` | Anahtar deposu şifresi |
| `KEY_ALIAS` | `ezan` |
| `KEY_PASSWORD` | Anahtar şifresi (genelde aynı şifre) |

### 3. Repo **public** olmalı
Uygulama güncellemeyi şifresiz olarak `api.github.com/repos/<repo>/releases/latest` adresinden kontrol eder.
Private repoda bu adres erişilemez.

### 4. Ezan sesi (isteğe bağlı)
`app/src/main/res/raw/ezan.mp3` dosyasını ekle (dosya adı küçük harf, tam olarak `ezan.mp3`).
Eklemezsen telefonun alarm sesi çalar.

### 5. Kodu GitHub'a gönder
`main` dalına push et. **Actions** sekmesinde derleme biter, **Releases** altında `ezan-vakti-v1.apk` çıkar.
Bu APK'yı telefona **bir kere** indirip kur.

## Sonraki güncellemeler
Kodda değişiklik yap → `main`'e push et → yeni Release otomatik çıkar.
Telefonda uygulamayı açınca "Güncelleme var" penceresi gelir → **Güncelle**.
İlk güncellemede Android "bilinmeyen uygulama yükleme" izni ister, bir kere açman yeterli.
Commit mesajın güncelleme penceresinde sürüm notu olarak görünür.

## Telefonda ilk açılışta
- Konum ve bildirim iznine **İzin ver**.
- "Alarm ve hatırlatıcılar" iznini aç (ezan tam vaktinde okunsun diye).
- **Pil kısıtlamasını kapat** düğmesinden uygulamayı "Kısıtlanmamış" yap (Xiaomi, Samsung, Huawei gibi telefonlarda önemli).
- **Ezanı dene** ile sesi test et.

## İki sürüm: github ve play
Her push'ta iki dosya derlenir:
- **github** sürümü: `ezan-vakti-vN.apk` → Releases'a yüklenir, uygulama içi güncelleme vardır.
- **play** sürümü: `app-play-release.aab` → Actions çalışmasının **Artifacts** bölümünden indirilir, Play Console'a yüklenir.
  Bu sürümde güncelleyici ve "bilinmeyen uygulama yükleme" izni yoktur (Play kuralı). Güncellemeleri Play yapar.

Hedef sürüm Android 16'dır (API 36). Play bunu 31 Ağustos 2026'dan beri zorunlu tutuyor.

Not: İki sürüm aynı paket adını (`com.ezanvakti.app`) kullanır. Play sürümünü kuracak kişinin önce GitHub APK'sını silmesi gerekir.

### Play Console için hazırlanacaklar
- Yeni kişisel hesapta: en az 12 test kullanıcısıyla 14 gün kesintisiz kapalı test.
- Gizlilik politikası sayfası (uygulama konum kullanıyor).
- "Veri güvenliği" formu: konum yalnızca telefonda kullanılır, vakit hesabı için yaklaşık konum Aladhan API'ye gönderilir.
- Ön plan hizmeti beyanı: `mediaPlayback`, ezan sesini çalmak için.
- Alarm izni: `SCHEDULE_EXACT_ALARM` (kullanıcı ayarlardan açar).
- Kullanım hakkına sahip olduğun bir ezan kaydı.

## Nasıl çalışıyor
- `PrayerTimes.kt`: Vakitler Aladhan API'den Diyanet yöntemiyle (method=13) aylık indirilir ve telefonda saklanır.
- `Scheduler.kt`: Sadece bir sonraki vakit için alarm kurar. Alarm çalınca bir sonrakini kurar.
- `AdhanService.kt`: Ezanı çalar. Bildirimde **Durdur** düğmesi vardır.
- `BootReceiver`: Telefon yeniden başlayınca, saat değişince veya uygulama güncellenince alarmı yeniden kurar.
- `src/github/.../Updater.kt`: GitHub Releases'ta daha yüksek sürüm numarası varsa APK'yı indirip kurulum ekranını açar.
