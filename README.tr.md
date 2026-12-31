# Modern Termux Advanced

[![Sürüm](https://img.shields.io/github/v/release/Furkan00487/modern-termux-advanced?label=s%C3%BCr%C3%BCm&color=00E5FF)](https://github.com/Furkan00487/modern-termux-advanced/releases/latest)
[![Release Derleme](https://github.com/Furkan00487/modern-termux-advanced/actions/workflows/release_build.yml/badge.svg)](https://github.com/Furkan00487/modern-termux-advanced/actions/workflows/release_build.yml)
[![Birim Testleri](https://github.com/Furkan00487/modern-termux-advanced/actions/workflows/run_tests.yml/badge.svg)](https://github.com/Furkan00487/modern-termux-advanced/actions/workflows/run_tests.yml)
[![Lisans: GPL-3.0-only](https://img.shields.io/badge/lisans-GPL--3.0--only-blue.svg)](LICENSE)

🌐 **[English](README.md)** | **[Türkçe](README.tr.md)**

---

**Modern Termux**, [Termux](https://github.com/termux/termux-app) Android terminal emülatörü ve Linux ortamının bir çatalıdır (fork). Dahili X11 grafik desteği, olay güdümlü yaşam döngüsü, çekmecede X11 kısayolları, ses ve mikrofon altyapısı ve imzalı sürüm paketleriyle gelir.

> Bu proje, [termux/termux-app](https://github.com/termux/termux-app) projesinin bir çatalıdır. Terminal emülasyon motoru, Linux kabuk ortamı ve paket ekosistemi orijinal upstream Termux projesine ve katkıda bulunanlarına aittir.

---

## İçindekiler

- [Neden Modern Termux?](#neden-modern-termux)
- [Temel Özellikler](#temel-özellikler)
- [Hızlı Başlangıç: X11 Grafik Masaüstü](#hızlı-başlangıç-x11-grafik-masaüstü)
- [Ses ve Mikrofon Yapılandırması](#ses-ve-mikrofon-yapılandırması)
- [Kullanıcı Arayüzü ve Çekmece Kısayolları](#kullanıcı-arayüzü-ve-çekmece-kısayolları)
- [Dahili CLI Komutları](#dahili-cli-komutları)
- [Kurulum](#kurulum)
- [İndirilen Dosyayı Doğrulama](#indirilen-dosyayı-doğrulama)
- [Sürüm Yükseltme ve Kaldırma](#sürüm-yükseltme-ve-kaldırma)
- [Kaynaktan Derleme](#kaynaktan-derleme)
- [Hata Ayıklama (Debugging)](#hata-ayıklama-debugging)
- [Katkıda Bulunma](#katkıda-bulunma)
- [Bağlantılar ve Kaynaklar](#bağlantılar-ve-kaynaklar)
- [Lisans](#lisans)

---

## Neden Modern Termux?

| Yetenek / Özellik | Upstream Termux | Modern Termux |
| :--- | :--- | :--- |
| **X11 Grafik Desteği** | Ayrı bir Termux:X11 APK'sı kurmayı gerektirir | Tek uygulamada dahili `:x11` motoru |
| **Durum Çubuğu İkonu** | Sabit terminal ikonu (`>_`) | Dinamik ikon: grafik ekrandayken `X_`, terminalde `>_` simgesine döner |
| **Pil ve İşlemci Verimliliği** | 200 ms aralıklı `serverWatchdog` döngüsüyle işlemciyi uyandırır | Olay güdümlü: yoklama döngüsü kaldırıldı; güncellemeler etkinlik yaşam döngüsünü izler |
| **X11 Yönetimi ve Ayarlar** | Manuel geçiş, ayrı uygulama ayar menüsü | Çekmecede geçiş butonu + uzun basarak ayarlar |
| **X11 Sanal Klavye** | Ek tuş çubuğu yalnızca Açık/Kapalı | 3 modlu kontrol (`Açık` / `Sadece yüzen klavye butonu` / `Kapalı`) ve konumu korunan sürüklenebilen buton |
| **Klavye Düzenleri (XKB)** | Harici paket kurulumu veya manuel ayar gerektirir | Dahili XKB arşivi (`xkb.zip`) ilk açılışta otomatik kurulur |
| **Mikrofon ve Ses** | İzin sorunları, harici script arayışı | `RECORD_AUDIO` izni + `termux-setup-microphone` scripti |
| **Görsel Tema ve Vurgu** | Standart koyu gri/siyah tema | Neon Camgöbeği (`#00E5FF`) tema ve özel simgeler |
| **Paket İmzası** | GitHub sürümleri herkese açık test anahtarıyla, F-Droid kendi anahtarıyla imzalanır | GitHub Actions üzerinde özel Release Keystore ile imzalı (v2, v3 & v3.2) |
| **Açılış Mesajı (MOTD)** | Standart İngilizce metin | Türkçe ve İngilizce MOTD |

---

## Temel Özellikler

- **Dahili X11 Ekran Sunucusu:** Termux:X11 motoru (`xserver 26.1.0`) doğrudan uygulama paketine gömülüdür; ayrı bir yan APK gerekmez.
- **GPU Donanım Hızlandırma Desteği:** X11 Tercihlerinde varsayılan olarak açık gelen GPU desteği ile X11 DRI3/Present `AHardwareBuffer` (`ABGR8888`/`ARGB8888`, modifier `1255` ve `1257`) sıfır-kopya tampon aktarımı, donanıma uyumlu Mesa Zink OpenGL köprüsü, isteğe bağlı `-glamor` veya deneysel `-glamor-extra` modu (ikisi de varsayılan kapalı, birlikte kullanılmaz) ve RGBA backing pixmap için `TX11_RGBA_BACKING=1` (`0` veya boşken kapalı) sunulur.
- **D-Bus ScreenSaver inhibit köprüsü:** Sunucu sürecinde `DBUS_SESSION_BUS_ADDRESS` tanımlıysa `org.freedesktop.ScreenSaver` (`Inhibit`, `UnInhibit`, `SimulateUserActivity`) istekleri ekranı açık tutar. Varsayılan kapalı `-enable-gnome-inhibit` bayrağı verildiğinde, mevcut bir oturum yöneticisinin yerine geçmeden `org.gnome.SessionManager` (`Inhibit`, `Uninhibit`, `IsInhibited`) için `suspend` (`4`) ve `idle` (`8`) bayrakları da desteklenir.
- **X11 zili ayarı (`bellBehaviour`):** Varsayılanı kapalıdır (`off`). **X11 Tercihleri -> Diğer -> X11 zili** altından `Titreşim` (`vibrate`, titreşim yoksa sese düşer) veya `Ses` (`beep`) seçilebilir.
- **Dinamik Bildirim Çubuğu Simgesi:** Kalıcı servis bildirimi mevcut çalışma alanınızı gösterir: X11 ekranı aktifken Neon Cyan `X_`, terminal oturumlarında ise Neon Cyan `>_` simgesi görüntülenir.
- **Sürüklenebilen X11 yüzen klavye butonu ve klavyeye bağlı gizleme:** **Ek tuş çubuğu** (`additionalKbdMode`) ayarında **Sadece yüzen klavye butonu** seçildiğinde ek tuş çubuğu gizlenir; tek dokunuşla sistem klavyesini açıp kapatan ve sürüklendiği konumu yön/çözünürlük değişimlerinde oransal olarak koruyan bir buton görünür. Android 11+ cihazlarda ek tuş çubuğu klavye kapalıyken otomatik gizlenecek şekilde ayarlanabilir.
- **Terminal `scroll-lock-default` ayarı:** `~/.termux/termux.properties` içinde `scroll-lock-default=true` (varsayılan: `false`) ayarlanarak yeni terminal oturumlarının `SCROLL` kilidi açık başlaması sağlanabilir.
- **Olay güdümlü yaşam döngüsü:** Termux:X11'deki 200 milisaniyelik `serverWatchdog` yoklama döngüsü kaldırılmıştır. Durum güncellemeleri `onActivityResumed` ve `onActivityPaused` yaşam döngüsünü izler.
- **Ses ve mikrofon desteği:** Uygulama `RECORD_AUDIO` iznine sahiptir; ses kaydı ve çalma işlemleri için `termux-setup-microphone` komutu dahili olarak sunulur.
- **Önceden Paketlenmiş XKB Klavye Yapılandırması:** X11 klavye haritaları doğrudan varlıklar (assets) içerisine gömülmüştür ve `$PREFIX/share/` altına otomatik açılır.
- **İmzalı tekil sürümler:** Her sürüm GitHub Actions üzerinde `arm64-v8a` mimarisi için derlenir ve v2, v3 ve v3.2 imza şemalarıyla doğrulanır.

---

## Hızlı Başlangıç: X11 Grafik Masaüstü

Modern Termux ile XFCE4 gibi Linux masaüstü ortamlarını doğrudan çalıştırabilirsiniz.

### 1. Masaüstü Ortamını Kurun

Terminalde şu komutları çalıştırın:

```bash
pkg update
pkg install xfce4 xfce4-terminal
```

### 2. Dahili X11 Sunucusunu Başlatın

X11 sunucusunu arka planda başlatın:

```bash
termux-x11 :0 &
```

### 3. Masaüstü Oturumunu Çalıştırın

Ekran değişkenini tanımlayın ve XFCE oturumunu başlatın:

```bash
export DISPLAY=:0
startxfce4 &
```

### 4. Grafik Ekrana Geçin

- Ekranın sol kenarından sağa doğru kaydırarak **Gezinme Çekmecesini (Drawer)** açın.
- Masaüstü ortamınıza anında geçmek için Neon Cyan **X11 butonuna** (`X_`) dokunun.

---

## Ses ve Mikrofon Yapılandırması

Modern Termux yerleşik mikrofon iznine (`RECORD_AUDIO`) sahiptir. PulseAudio ve ALSA kullanarak hem terminal hem de X11 uygulamaları için çift yönlü (oynatma ve kayıt) ses altyapısı kurabilirsiniz.

### 1. Mikrofon İznini Verin

Dahili mikrofon yetkilendirme komutunu çalıştırın:

```bash
termux-setup-microphone
```

Açılan sistem iletişim kutusunda **İzin Ver** (Uygulamayı kullanırken) seçeneğini işaretleyin.

### 2. Ses Paketlerini Kurun

```bash
pkg install pulseaudio alsa-utils
```

### 3. PulseAudio Sunucusunu OpenSL ES ile Başlatın

Android donanımına doğrudan erişmek ve TCP köprüsü kurmak için PulseAudio'yu şu komutla çalıştırın:

```bash
pulseaudio --start \
    --load="module-native-protocol-tcp auth-ip-acl=127.0.0.1 auth-anonymous=1" \
    --load="module-sles-sink" \
    --load="module-sles-source" \
    --exit-idle-time=-1
```

> [!TIP]
> Bu komutu `~/.bashrc` dosyanıza veya X11 başlatma betiğinize ekleyerek her açılışta ses sunucusunun otomatik devreye girmesini sağlayabilirsiniz.

### 4. Ses Çalma ve Kayıt Testi

- **Mikrofon Kayıt Testi (ALSA):**
  5 saniyelik ses kaydı alın:
  ```bash
  arecord -D pulse -f cd -d 5 deneme.wav
  ```
- **Kayıt Oynatma Testi (ALSA):**
  Kaydettiğiniz sesi dinleyin:
  ```bash
  aplay -D pulse deneme.wav
  ```
- **PulseAudio Doğrudan Araçları:**
  `parec` ve `paplay` ile de test edebilirsiniz:
  ```bash
  parec --format=s16le --rate=44100 --channels=2 > ses_kaydi.raw
  paplay --format=s16le --rate=44100 --channels=2 ses_kaydi.raw
  ```

---

## Kullanıcı Arayüzü ve Çekmece Kısayolları

Terminalin sol gezinme çekmecesi X11 ortamı için özel kontroller içerir:

- **Çekmeceyi Açma:** Terminal ekranını sol kenardan sağa kaydırın veya çekmece çubuğuna dokunun.
- **X11 Butonuna Dokunma (Tek Tık):** Neon Cyan `X_` butonuna tek dokunuş grafik X11 ekranını anında ön plana getirir.
- **X11 Butonuna Uzun Basma:** `X_` butonuna basılı tuttuğunuzda doğrudan **X11 Tercihleri** (`LoriePreferences`) açılır. Buradan:
  - Ekran çözünürlüğü, ölçekleme ve DPI ayarlarını,
  - Dokunmatik modlarını (İzleme dörtgeni / Trackpad, Doğrudan Dokunma veya Sanal Fare),
  - Yazılımsal ve Donanımsal işleme (Renderer) seçeneklerini,
  - Sanal klavye davranışlarını, Android 11+ klavyeye bağlı gizleme ayarını ve ek tuş çubuğu düzenini (kısa ekran/klavye yüksekliğine uyum sağlayan ve uzun satırları kırmadan kaydırılan JSON penceresiyle) yapılandırabilirsiniz.
  - Devre dışı bağımlı ayarlara dokunduğunuzda ilgili önkoşul ayarına kaydırılır ve o kontrol vurgulanır.
  - **Diğer** bölümünden **X11 zili** (`bellBehaviour`: `Kapalı`, `Titreşim` veya `Ses`; varsayılan `Kapalı`) ayarlanabilir.

---

## Dahili CLI Komutları

Modern Termux, `$PREFIX/bin` içerisine otomatik olarak şu araçları yerleştirir:

### `termux-x11`
Gömülü motor ve yerel kütüphaneleri kullanarak X11 görüntü sunucusunu başlatır:
```bash
termux-x11 :0 [seçenekler]

# İsteğe bağlı Glamor modu (varsayılanı kapalı):
termux-x11 :0 -glamor

# Deneysel Glamor üçlü tampon (root ring), flip guard ve shadow refresh
# (-glamor ile birlikte kullanılmaz):
TX11_RGBA_BACKING=1 termux-x11 :0 -glamor-extra

# D-Bus ScreenSaver köprüsü (DBUS_SESSION_BUS_ADDRESS'in sunucuya ulaşması için
# termux-x11'i dbus-run-session içinde başlatın):
dbus-run-session -- termux-x11 :1 -xstartup xfce4-session

# İsteğe bağlı org.gnome.SessionManager inhibit köprüsü (varsayılanı kapalı):
dbus-run-session -- termux-x11 :1 -enable-gnome-inhibit -xstartup xfce4-session
```

`-xstartup "dbus-launch ..."` D-Bus'ı alt süreçte başlattığı için adres X11 sunucusuna ulaşmaz; bunun yerine `termux-x11` komutunu `dbus-run-session` ile sarmalayın.

### `termux-x11-preference`
X11 ayarlarını doğrudan terminalden veya scriptler içerisinden okumanızı ve değiştirmenizi sağlar:
```bash
# Tüm ayarları ve mevcut değerleri listeleyin:
termux-x11-preference list

# Ayarları güncelleyin (örn. ölçekleme ve tam ekran):
termux-x11-preference displayScale:100 fullscreen:true

# X11 zili için titreşimi açın (off, vibrate veya beep):
termux-x11-preference bellBehaviour:vibrate
```

### `termux-x11-env`
X11 uygulamalarını telefonun donanım GPU'sunu (Vulkan/Zink köprüsü) kullanarak hızlandırılmış olarak başlatır:
```bash
# Donanım hızlandırmalı Firefox başlatın:
termux-x11-env firefox

# Genel herhangi bir 3D/X11 uygulamasını GPU ile çalıştırın:
termux-x11-env glxgears
```

### `termux-setup-microphone`
Android sistemine yayın (broadcast) göndererek mikrofon izni isteme iletişim kutusunu tetikler (`android.permission.RECORD_AUDIO`).

### `termux-motd-refresh`
**Modern Termux:MOTD** eklentisi kuruluysa anlık Pil, RAM, Depolama ve Çalışma Süresi bilgilerini içeren dinamik karşılama ekranını yeniler ve basar. Eklenti kurulu değilse kırmızı ve sarı renkli bir hata mesajıyla eklentinin kurulmasını ister.

---

## Kurulum

Modern Termux, **Android 7.0 veya daha yeni** bir sürüm ve **`arm64-v8a`** işlemci mimarisi gerektirir.

1. [En Son Sürümler (Releases)](https://github.com/Furkan00487/modern-termux-advanced/releases/latest) sayfasını açın.
2. `termux-app-advanced_v<surum>-apt-android-7-github-release_arm64-v8a.apk` ve ilgili `termux-app-advanced_v<surum>-apt-android-7-github-release_sha256sums.txt` dosyasını indirin.
3. [İndirmeyi doğrulayın](#indirilen-dosyayı-doğrulama) ve APK dosyasını kurun.

### Diğer Termux Sürümleriyle Uyumluluk

Modern Termux kendine özel bir imza anahtarıyla imzalanmıştır. Android güvenlik politikası gereği F-Droid, Google Play veya resmi GitHub sürümleri üzerine doğrudan güncelleme yapılamaz (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).

Geçiş yapmak için:
1. Gerekirse [mevcut Termux verilerinizi yedekleyin](https://wiki.termux.com/wiki/Backing_up_Termux) (kaldırma sırasında silinmemesi için `/data/data/com.termux` dışına kaydedin):
   ```bash
   termux-setup-storage
   tar -zcf /sdcard/termux-backup.tar.gz -C /data/data/com.termux/files ./home ./usr
   ```
2. Kurulu Termux uygulamasını ve varsa eklentilerini (Termux:API vb.) kaldırın.
3. Modern Termux APK'sını yükleyin (isteğe bağlı geri yükleme: `tar -zxf /sdcard/termux-backup.tar.gz -C /data/data/com.termux/files --recursive-unlink --preserve-permissions`).

---

## İndirilen Dosyayı Doğrulama

Dosyaların bulunduğu dizinde SHA-256 sağlama toplamını kontrol edin:

```bash
sha256sum -c termux-app-advanced_v<surum>-apt-android-7-github-release_sha256sums.txt
```

APK imzasını `apksigner` ile kontrol edin:

```bash
apksigner verify --verbose termux-app-advanced_v<surum>-apt-android-7-github-release_arm64-v8a.apk
```

Çıktıda **v2**, **v3** ve **v3.2** (hibrit PQC) imza şemalarının geçerli (`true`) olduğu görülmelidir:

```
Verified using v2 scheme (APK Signature Scheme v2): true
Verified using v3 scheme (APK Signature Scheme v3): true
Verified using v3.2 scheme (APK Signature Scheme v3.2): true
```

---

## Sürüm Yükseltme ve Kaldırma

- **Sürüm Yükseltme:** Yeni bir Modern Termux APK'sını eskisinin üzerine kurduğunuzda verileriniz ve kurulu paketleriniz korunur. `versionCode` arttığında uygulama otomatik olarak "Başlangıç paketleri güncelleniyor…" diyaloğunu açar, MOTD'yi ve dahili scriptleri yeniler.
- **Kaldırma:** Cihazınızda **Ayarlar** -> **Uygulamalar** -> **Modern Termux** yolunu izleyerek uygulamayı kaldırabilirsiniz. Android 10+ cihazlarda sistem Ayarları'ndan kaldırırken **uygulama verilerini koru** seçeneği çıkar (`android:hasFragileUserData="true"`). Bunu yalnızca aynı imzalı Modern Termux APK'sını yeniden kuracaksanız işaretleyin. Farklı imzalı bir Termux sürümüne (ör. Upstream Termux/F-Droid) geçerken veya depolamayı boşaltırken işaretlemeyin; aksi halde yeni kurulum `INSTALL_FAILED_UPDATE_INCOMPATIBLE` hatası verir. Korunan verileri sonradan temizlemek için aynı imzalı Modern Termux APK'sını tekrar kurup kutucuğu işaretlemeden kaldırabilir ya da `adb uninstall com.termux` komutunu çalıştırabilirsiniz.

---

## Kaynaktan Derleme

Yerel derleme için CI imzalama secret'larına ihtiyacınız yoktur.

### Gereksinimler

- **Git**
- **JDK 17** (CI Temurin 17 kullanır; v3.2 imzalama adımı ayrıca JDK 25 ve `build-tools;37.*` kullanır)
- **`compileSdk` `37` (minor `2`)**, **NDK `29.0.14206865`** ve **CMake `3.22+`** içeren **Android SDK**
- Ortam değişkeni olarak `ANDROID_HOME` (veya `ANDROID_SDK_ROOT`) tanımlı olmalı ya da depo kökündeki `local.properties` dosyasında `sdk.dir=/Android/Sdk/yolu` bulunmalıdır

### Adımlar

```bash
# Yerel X11 alt modülleriyle birlikte depoyu klonlayın
git clone --recurse-submodules https://github.com/Furkan00487/modern-termux-advanced.git
cd modern-termux-advanced

# --recurse-submodules olmadan klonladıysanız alt modülleri çekin:
git submodule update --init --recursive

# Birim testlerini çalıştırın
./gradlew testDebugUnitTest

# Debug APK derleyin (yerel debug anahtarıyla otomatik imzalanır)
./gradlew downloadBootstraps assembleDebug

# Sürüm (release) APK'sını derleyin
./gradlew downloadBootstraps assembleRelease
```

### Çıktılar ve İmzalama

- **Debug APK:** `app/build/outputs/apk/debug/` (test için doğrudan kurulabilir)
- **Release APK:** `app/build/outputs/apk/release/`
- CI üzerindeki sürüm imzalama adımı `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEYSTORE_ALIAS`, `V32_KEYSTORE_BASE64`, `V32_KEYSTORE_PASSWORD`, `LINEAGE_CLASSICAL_BASE64` ve `LINEAGE_PQC_BASE64` secret'larını kullanır (v2, v3 ve v3.2 hibrit PQC imzalama için).
- Yerel derlemede bu değişkenler yoksa `assembleRelease` imzasız APK üretir. Kurmadan önce kendi anahtarınızla imzalayın:
  ```bash
  apksigner sign --ks /anahtar/yolu.jks --out app-signed.apk app/build/outputs/apk/release/<imzasiz>.apk
  ```
- İmza anahtarı farklı olduğu için yerel derlenmiş APK, resmi sürümün üzerine güncelleme olarak kurulamaz.

---

## Hata Ayıklama (Debugging)

Modern Termux varsayılan olarak cihaz dilini takip eder (Ayarlar'dan Sistem varsayılanı, Türkçe veya İngilizce seçilebilir). Sorun giderme günlüklerini toplamak için:

1. **Ayarları Açın:**
   - Ekranı sol kenardan kaydırıp dişli simgesine (**Ayarlar**) dokunun, ya da
   - Terminal ekranına basılı tutup **Ayarlar** seçeneğini belirleyin.
2. **Günlük Düzeyine Gidin:**
   - **Modern Termux** başlığına dokunun.
   - **Hata Ayıklama** seçeneğine dokunun.
   - **Günlük Kaydı** altında bulunan **Günlük Düzeyi** seçeneğini açın.
3. **Düzeyi Değiştirin:**
   - **Ayrıntılı (Verbose)** veya **Hata Ayıklama (Debug)** seçin.
   - İşlem bittikten sonra aşırı log yazımını ve pil tüketimini önlemek için yeniden **Normal** düzeyine getirin.

Günlükleri doğrudan Termux içerisinden incelemek için:
```bash
logcat -d | grep -i "com.termux"
```

Veya bağlı bir bilgisayardan ADB üzerinden:
```bash
adb logcat -s "termux:*"
```

---

## Katkıda Bulunma

- Değişikliklerinizi odaklı tutun ve PR açmadan önce `./gradlew testDebugUnitTest` komutunu çalıştırın.
- Commit mesajlarında [Conventional Commits](https://www.conventionalcommits.org) standardını kullanın (örn. `feat: dinamik bildirim ikonu eklendi`).
- Yeni bir sürüm hazırlarken `gradle.properties` dosyasındaki `appVersionCode` (+1 artış) ve `appVersionName` (SemVer `major.minor.patch`) değerlerini güncelleyin (`app/build.gradle.kts` ve kütüphane modülleri bu değerleri buradan okur).
- Modüler mimariyi korumak adına ortak yardımcı sınıfları `termux-shared` kütüphanesi içerisine yerleştirin.

---

## Bağlantılar ve Kaynaklar

- [Termux Docs](https://termux.dev/docs)
- [Termux Wiki (Kullanımdan Kaldırıldı)](https://wiki.termux.com/wiki/)
- [Termux Paket Deposu](https://github.com/termux/termux-packages)
- [Termux Dosya Sistemi Mimarisi](https://github.com/termux/termux-packages/wiki/Termux-file-system-layout)
- [RUN_COMMAND Intent ile Komut Çalıştırma](https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent)

---

## Lisans

Telif Hakkı (c) 2026 Furkan00487 (değişiklikler ve özgün katkılar). Üst kaynak kodların telif hakkı [Termux](https://github.com/termux/termux-app) katkıcılarına aittir.

Modern Termux, [GNU General Public License v3.0 only (`GPL-3.0-only`)](LICENSE) altında lisanslanmıştır.
- Değişiklik bildirimleri, üst depo kaynağı ve Karşılık Gelen Kaynak (Corresponding Source: GPLv3 §5(a) & §6) detayları [`NOTICE`](NOTICE) dosyasında yer alır.
- [`x11/`](x11/NOTICE) modülündeki entegre X11 görüntü sunucusu [termux/termux-x11](https://github.com/termux/termux-x11) (`GPL-3.0-only`) projesinden türetilmiştir; atıf, değişiklik özeti ve üçüncü taraf bileşen bildirimleri (`lorie/shm` dahil) için [`x11/NOTICE`](x11/NOTICE) dosyasına bakınız.
- Release APK'larının içerdiği Termux bootstrap arşivlerindeki (ve paketlendiği durumda `mksh` için) GPL lisanslı paketlerin karşılık gelen kaynak kodları, derlemede kullanılan bootstrap sürümü için [termux/termux-packages](https://github.com/termux/termux-packages) deposundan temin edilebilir (detaylar: [`NOTICE`](NOTICE)).
- [Terminal Emulator for Android](https://github.com/jackpal/Android-Terminal-Emulator) projesinden alınan terminal emülasyon kodları Apache 2.0 lisansına tabidir (`terminal-view` ve `terminal-emulator`).
- Diğer lisans detayları için `termux-shared/LICENSE.md` dosyasını inceleyebilirsiniz.
