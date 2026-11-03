# FilmHub — Android TV, Tablet ve Telefon için Codex Ürün ve Mimari Blueprint'i

> **Belge türü:** Ürün/mimari giriş belgesi ve tarihsel başlangıç planı
>
> **Sürüm:** 3.0 — 03.11.2026; güncel kararlar proje içindeki V3 belgesine bağlandı
>
> **Hedef platformlar:** Android TV / Google TV, Android tablet ve Android telefon  
> **Uygulama dili:** Türkçe (sonradan yerelleştirmeye uygun)  
> **Başlangıç koşulu:** Mevcut Android TV projesi üzerinden ilerleme; mevcut kodu incelemeden mimariyi yıkıp yeniden kurma.  
> **Kaynak:** `FilmHub_AndroidTV_Mimari_Blueprint_v1 (1).pdf` (11 sayfa, v1.0, 27.10.2026).

## Güncel V3 kararları ve belge önceliği

**Güncel ürün tasarımının asıl kaydı [FilmHub_V3_Urun_ve_Teknik_Tasarim.md](FilmHub_V3_Urun_ve_Teknik_Tasarim.md) dosyasıdır.** Kullanıcı, görüşmede toparlanan kararların 03.11.2026 tarihinde belgelere işlenmesini istedi. Bu belge güncellemesi kalan V3 özelliklerini geliştirme/test izni veya tamamlanma beyanı değildir.

- **Hedef:** Ortak, tekilleştirilmiş, güncel oynatılabilir içerik kataloğu; hazır adaptörler ve açık analiz/onayla kaynak ekleme. URL geçmişi, onaylı kaynak kaydı değildir.
- **Ekranlar:** Ana Sayfa / Filmler / Diziler / Videolar / Listem; TV sol menü, mobil alt menü + Diğer. Kaynak/oynatma yönetimi ilgili Ayarlar/Diğer alanından erişilir.
- **Ana sayfa:** Kısa/kompakt üst alan; İzlemeye Devam Et, **Keşfet**, Son Eklenenler, tür rafları. İlk sürümde kişisel öneri algoritması yok.
- **Filmler ve Diziler:** Üstte kalıcı filtre satırı yerine tür rafları ve arama. Tür başlığı/Tümünü gör ilgili kataloğu açar; Geri aynı kart/raf/kaydırmaya döner. **Arama sonuçlarında** içerik tipi ve tür filtreleri korunur.
- **Kartlar:** TV/geniş yerleşimde sağ kısa önizleme; doğru kaynaklı puan, varsa yıl/süre/tür/açıklama. Film/dizi kartı detay, devam kartı ve video kartı doğrudan oynatıcı açar.
- **Oynatma:** Mevcut Media3 korunur; desteklenen kalite/kaynak/ses/altyazı/görüntü seçenekleri, cihazda hatırlanan dil/altyazı ve aynı edition için tek uygun alternatif denemesi hedeflenir.
- **Metadata:** TMDB koşulları değerlendirilerek adaydır; TMDB puanı IMDb diye gösterilmez. Belirsiz kimlik eşleşmesi otomatik birleştirilmez; kullanıcı incelemesine bırakılır.
- **Koruma:** Mevcut favori, Archive ilerleme/gizleme, URL geçmişi, adaptörler, odak ve oynatıcı sıfırdan yazılmaz. Yeni ortak kimliğe geçiş sürümlü ve veri kaybını önleyen plan gerektirir.
- **Teknoloji:** Gerçek uygulama Kotlin + Activity/XML + ViewBinding'dir. V3 için Compose'a geçiş, modül taşıma veya backend zorunluluğu yoktur. QR temel katalog/oynatıcı sonrasındadır.

### Şu anda gerçekte ne uygulanmış durumda?

SOURCE-REGISTRY-001 ile ayrı onaylı kaynak deposu/analiz/yönetim ve etkin-kayıt Home bağlantısı uygulanmıştır. Ardından V3-DATA-001 ile kartlarda tür/sağlayıcı ayrımlı kimlik temeli ve mevcut Archive favori/konumunu okuyan salt okunur eski-anahtar köprüsü eklenmiştir; yazma anahtarları/Room şeması değişmemiştir. V3-CATALOG-STORE-001 başarılı canlı yüklemelerin sınırlı metadata'sını ayrı AtomicFile indeksinde tutar; bu kayıtlar kart/oynatma üretmez. **Bunlar güncel oynatılabilirlik doğrulaması, tam ortak Content/Availability kataloğu veya TMDB entegrasyonu değildir.** Diğer ekran taslakları otomatik olarak uygulanmış sayılmaz.

Güncel kanıt ve kısıtlamalar için [CURRENT_STATE.md](CURRENT_STATE.md); gerçek dosyalar ve davranış için [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md); testler ve yapılmayan kontroller için [VALIDATION_BACKLOG.md](VALIDATION_BACKLOG.md) okunur. Son kullanıcı talimatı bu dosyalardan önce gelir.

## Tarihsel v2 başlangıç planı — 27.10.2026

**Aşağıdaki içerik önceki tasarımın izlenebilirliği için korunmuştur. Güncel V3 ile çelişen kısımları yürürlükte değildir.** Özellikle demo-first P0, Compose önerisi, büyük TV hero, eski menüler ve aşama sırası güncel uygulama veya zorunlu geçiş şartı olarak okunmamalıdır. Tekrarlanan “ilk görev/onay” ifadeleri tamamlanmış işleri yeniden başlatmaz; geçerli çalışma kapsamı kullanıcının son talimatıdır.

### v2 — Codex için öncelikli çalışma talimatı

**Bu belgeyi projenin hedef mimarisi ve ürün davranışı için esas al.** Bu bir sıfırdan proje oluşturma emri değildir. İlk yanıtında mevcut repository'yi incele, eksikleri değerlendir ve uygulama planını üret. **Kullanıcı onaylamadan büyük refactor, modül taşıma, kapsamlı dosya silme veya dış veri kaynağı/scraper/backend geliştirmesi yapma.** Küçük değişiklikler gerektiğinde mevcut davranışı bozma; hangi dosyaya neden dokunacağını belirt.

**Kritik kapsam değişikliği:** Kaynak PDF, Android TV-first bir ürünü tarif eder. Bu sürümde FilmHub, **TV + tablet + telefon üzerinde gerçekten kullanılabilir bir Android uygulamasıdır**. TV'de uzaktan kumanda ve D-pad deneyimi, telefon/tablette dokunmatik ve uyarlanabilir düzen eşit derecede ürün gereksinimidir. Telefon için TV ekranının küçültülmüş halini, TV için de büyütülmüş telefon arayüzünü üretme.

### İlk görev — sadece analiz ve plan

1. Repository dosya ağacını, Gradle/Kotlin/Compose sürümlerini, giriş noktalarını, manifestleri, mevcut ekranları, navigation ve oynatıcıyı çıkar.
2. Nelerin halihazırda çalıştığını; TV, tablet ve telefon desteğini ayrı ayrı raporla. Gerçekte görmediğin kod veya özellik hakkında çalışıyor varsayımı yapma.
3. Bu belgeyle bir **gap analizi** oluştur: `var / kısmen var / yok / belirsiz`, etkilenen dosyalar, risk, önerilen küçük adımlar.
4. Korunacak mevcut kodu, genişletilecek noktaları, gereksiz büyük refactor gerektirmeyen çözümü belirt.
5. **M1-M2 ve telefon/tablet uyumlulaştırması** için bağımlılığa göre sıralı iş planı ve cihaz matrisi öner.
6. Değişiklik uygulamadan önce onay bekle. Kullanıcı uygulama yapmanı açıkça isterse yalnızca onaylanan kapsamı uygula.

---

## 1. Ürün vizyonu ve kapsam

FilmHub; film ve dizileri keşfetme, detay görüntüleme, sezon/bölüm seçme, izinli videoları oynatma, kaldığı yerden devam etme ve favori listesi tutma işlevleri sunan katalog temelli bir uygulamadır. İlk sürüm **yerel demo katalogla, internet olmadan katalog gezintisini mümkün kılar**. İleride onaylı farklı katalog kaynakları, provider adaptörleri ve gerekirse ayrı API eklenebilir.

### Tasarım ve ürün ilkeleri

1. **Çoklu cihaz, ortak ürün:** TV, tablet ve telefon aynı film/dizi kimliklerini, kullanım geçmişini, ayar sözleşmelerini ve oynatma akışını kullanır; ancak UI cihazın giriş yöntemine göre şekillenir.
2. **TV için kumanda-first:** D-pad, OK, Back, Play/Pause, odak yönetimi ve odağa geri dönüş zorunludur.
3. **Telefon/tablet için touch-first:** Dokunma, dikey kaydırma, yatay raf kaydırma, geri navigasyon, sanal klavye, uygun dokunma alanları zorunludur.
4. **Source-agnostic:** UI, verinin yerel katalogdan, adaptörden veya ileride API'den geldiğini bilmez.
5. **Açık katman sınırları, ölçülü modülerlik:** Gereksiz Gradle modülü üretme; sorumlulukları ilk etapta paketlerle ayırmak kabul edilir.
6. **Önce çalışan P0:** Katalog, detay, dizi sezon/bölüm akışı, oynatıcı, kullanıcı durumu, responsive UI ve TV focus ilk önceliktir.
7. **İzinli oynatma:** Telif, erişim yetkisi, DRM, hizmet şartları korunur. Erişim kontrolünü aşma, DRM atlatma ve her rastgele URL'yi çözme iddiası yoktur.
8. **Durum yönetimi:** Loading, Content, Empty, Offline, Network Error, Unsupported Stream, Expired URL ve Access Denied ayırt edilir.
9. **Performans ve erişilebilirlik:** Düşük güçlü TV cihazları ve orta segment mobil cihazlar için makul bellek kullanımı, lazy listeler, görsel placeholder ve okunabilir tipografi.

### P0, P1, P2 sınırları

| Aşama | Dahil | Dahil değil |
|---|---|---|
| **P0 / şimdi** | Android TV + telefon + tablet çalışır uygulama iskeleti; yerel katalog; Home, Movies, Series, Search, Details, My List, Settings, Player; responsive navigation; TV focus; Media3 ile izinli örnek akış; yerel ilerleme/favoriler | Site tarama, belirsiz yayın URL'si çözme, sunucu, hesap sistemi, Samsung paketi |
| **P1 / sonraki** | Arama/filtreleri zenginleştirme, yerel cache, onaylı bir provider adaptörü, kaynak yönetimi, gelişmiş player/cihaz entegrasyonları | Genel internet tarayıcısı varsayımı |
| **P2 / ileriki** | Çoklu provider, gerekirse backend/API, çoklu cihaz senkronizasyonu, QR veya web'den kaynak yönetimi, Samsung Tizen için ayrı istemci | Android kodunun Tizen'e doğrudan taşınacağı varsayımı |

**Kaynak PDF'den korunan karar:** Netflix benzeri katalog odaklı UX; altta Stremio benzeri çoklu kaynak mimarisine uygun bağımsız sözleşmeler. Kaynak seçimi yalnızca gerçekten gerektiğinde görünür.

**Bu sürümde eklenen karar:** TV, tablet ve telefon P0'dan itibaren desteklenir; TV tek başlangıç platformu olarak kabul edilmez. Geliştirme sırası mevcut repo ve risklere göre planlanır, fakat P0 kabulünde üç cihaz sınıfı da doğrulanır.

---

## 2. Platform ve UI stratejisi

### 2.1 Android uygulama yaklaşımı

**Varsayılan öneri:** Ortak Kotlin/domain/data/player altyapısı üstünde, çalışma anında cihaz tipine ve kullanılabilir pencere alanına göre uyarlanan Android uygulaması. İlk aşamada tek uygulama modülü veya mevcut repo yapısını koruyan az sayıda modül yeterlidir. Ayrı TV/mobile entry point veya flavor oluşturma gereksinimini **mevcut manifest ve UX ihtiyacına göre** değerlendir; otomatik olarak yeni proje açma.

- TV'yi sadece ekran genişliğinden tespit etme. TV deneyimini Android TV / leanback / `UiModeManager` gibi platform sinyalleri ve gerçek cihaz davranışıyla seç; launcher girişlerini ayrı doğrula.
- Telefon/tablet düzenini yalnızca "cihaz ismine" göre değil, **mevcut pencere genişliği, yönü ve çoklu pencere durumuna** göre uyarla.
- TV tarafında TV uyumlu Compose bileşenleri ve kumanda odağı; dokunmatik tarafta Android Jetpack Compose + Material 3 yaklaşımını kullan. Aynı UI bileşenini iki platforma zorla uydurma. Ortak olanlar **domain, ViewModel/UI state, repository sözleşmeleri ve tasarım tokenları** olsun.
- TV, tablet ve telefonda katalog ve oynatıcı aynı iş kurallarını paylaşır.
- Android TV launcher ve mobil launcher görünürlüğünü/manifest yapılandırmasını doğrula; mevcut projedeki API seviyeleriyle uyumlu, gerçekten çalışan çözüm öner.
- Play Store yayınlama, Android TV dağıtım detayları ve mağaza görselleri P0 kapsamı dışındadır; ileride ayrıca incelenir.

### 2.2 Uyarlanabilir düzen ilkeleri

Mobil/tablet pencere genişliği için **başlangıç önerisi** (kesin eşik ancak mevcut AndroidX API ve uygulama testi sonrası seçilir):

| Pencere sınıfı | Örnek cihaz/durum | Ana gezinme | Katalog ve detay UX |
|---|---|---|---|
| **Compact**: < 600 dp | Telefon portrait; tablet split-screen | Alt navigasyon veya erişilebilir kompakt çözüm | Tek sütun/uygun kart ızgarası, dikey scroll, dokunmatik hero, tam ekran detay |
| **Medium**: 600–839 dp | Büyük telefon landscape / küçük tablet | Navigation rail veya uyarlanabilir alt navigasyon | Daha çok kart sütunu, dengeli boşluk ve görsel/metin oranı |
| **Expanded**: >= 840 dp | Tablet geniş pencere | Navigation rail veya gerektiğinde kalıcı drawer | Geniş grid, uygun alanlarda iki panelli liste/detay |
| **TV**: cihaz modu | Android TV / Google TV | D-pad ile kullanılabilen daraltılabilir yan menü | Büyük hero, yatay raflar, net focus ve 10-foot UX |

> Bu dp aralıkları **mobil/tablet için mimari başlangıç önerisidir**, PDF'de yer alan kesin rakamlar değildir. TV ayrı etkileşim modudur. Katlanabilir ekran / split-screen ve pencere boyutu değişimleri bozuk ekran oluşturmamalı.

### 2.3 Giriş yöntemleri: davranış sözleşmesi

| İhtiyaç | TV | Telefon | Tablet |
|---|---|---|---|
| Gezinme | D-pad + OK + Back | Touch, swipe, sistem geri | Touch, swipe, gerekiyorsa klavye/fare |
| Odak/selection | Görünür focus border, hafif scale, kontrast | Press/ripple ve erişilebilir durum | Touch state; harici klavye varsa görünür focus |
| Arama | TV klavyesi/IME, kumandayla erişilebilir | Sanal klavye ve açık arama alanı | Klavye/IME, geniş sonuç düzeni |
| İçerik rafı | Yatay D-pad geçişi | Dokunarak/yatay kaydırarak | Kaydırılabilir raf veya geniş grid |
| Back | Önce overlay, sonra sayfa; player → details | Sistem geri hareketi/düğmesi; aynı mantık | Sistem geri / klavye Esc; aynı mantık |
| Player | Kumanda Play/Pause/seek | Dokunarak kontrol katmanı ve seek | Touch + opsiyonel klavye/medya tuşları |
| Bellek | Raf + kart odağı + scroll | Liste scroll + navigation state | Liste/panel scroll + seçili içerik |

**Kritik:** Telefon/tablet kullanımında odak çerçevesini sürekli göstermek gerekmiyor; fakat harici klavye/D-pad bağlandığında odak kaybolmamalı. TV'de yalnızca touch ile erişilebilen kontrol bulunmamalı.

### 2.4 Yön, sistem UI ve ergonomi

- Telefon için portrait katalog öncelikli; landscape'de de bozulmayan düzen. Player uygun koşullarda landscape/tam ekran tercih edebilir; gereksiz ekran yönü kilidi koyma.
- Tablet hem portrait hem landscape ve split-screen çalışır; geniş alan olduğunda daha fazla içerik göster, metni ekrana rastgele büyütme.
- Mobilde status bar/navigation bar ve edge-to-edge insets; TV'de overscan/safe area gözet.
- Dokunmatik hedefleri Android erişilebilirlik rehberlerine uygun tasarla (genellikle en az 48 × 48 dp hedef); TV'de koltuktan okunabilir tipografi kullan.
- Dinamik pencere değişiminde scroll, seçim, oynatma pozisyonu ve unsaved kullanıcı durumu gereksiz sıfırlanmasın.

---

## 3. Yüksek seviyeli mimari

```text
                    ┌───────────────────────────────────────────┐
                    │ PRESENTATION / PLATFORM-ADAPTIVE UI       │
                    │ TV UI | Phone UI | Tablet UI              │
                    │ Home, Catalog, Search, Details, Player,   │
                    │ My List, Settings                         │
                    └───────────────────┬───────────────────────┘
                                        │ ViewModel + StateFlow
                    ┌───────────────────▼───────────────────────┐
                    │ DOMAIN                                    │
                    │ Catalog / Details / Favorites /           │
                    │ Watch Progress / Request Playback          │
                    └───────────────────┬───────────────────────┘
                                        │ Repository interfaces
                    ┌───────────────────▼───────────────────────┐
                    │ DATA                                      │
                    │ Local demo data / Room / DataStore /      │
                    │ optional remote data                      │
                    └───────────────────┬───────────────────────┘
                                        │ isolated integrations
                    ┌───────────────────┴───────────────────────┐
                    │ SOURCE ENGINE       PLAYER ENGINE         │
                    │ (later adapters)    Media3 + MediaSession │
                    │ authorized data     platform-specific UI  │
                    └───────────────────────────────────────────┘
```

**Bağımlılık kuralları:**

- UI/Domain doğrudan HTML selector, kaynak sitenin URL düzeni, scraper veya Media3/ExoPlayer somut sınıflarına bağımlı olmasın.
- Source Engine ve Player Engine ayrı sorumluluklardır. Resolver, oynatılabilir içeriğin izinli tanımını verir; player bunu tüketir.
- TV/phone/tablet farklı UI kabukları aynı domain use case ve repository arayüzlerini kullanır.
- Uygulamanın kendi Content ID'si ile provider Source ID'sini karıştırma.
- Oynatma URL'sini değişmez kalıcı içerik kaydı olarak saklama; geçici/imzalı olabilir.
- Kullanıcı listesi ve ilerlemesi içerik güncellendi diye kaybolmamalı.

### Teknoloji tercihleri

| Katman | Öneri | Not |
|---|---|---|
| Dil | Kotlin | Mevcut repository standardını değerlendir |
| UI | Jetpack Compose; TV'ye özgü bileşenler + mobile/tablet Material 3 | Platforma uygun navigation ve ergonomi |
| Ekran durumu | MVVM + StateFlow + Coroutines | Tek yönlü veri akışı |
| DI | Hilt veya mevcut tutarlı DI | Gereksiz DI dönüşümü yapma |
| Veritabanı | Room | Katalog cache'i, favoriler, izleme durumu |
| Ayarlar | DataStore | Dil, tema, kaynak tercihleri, player ayarları |
| Player | AndroidX Media3 ExoPlayer + MediaSession | MP4 / HLS / DASH desteği cihaz ve akışa bağlı |
| Ağ | OkHttp + gerekliyse üst istemci katmanı | P0 için dış servis şart değil |
| Görseller | Compose uyumlu image loader | Placeholder, memory/disk cache |
| Navigasyon | Mevcut Compose Navigation çözümü | Save/restore state davranışları |
| Adaptivity | Mevcut Kotlin/Compose ile uyumlu window-size yaklaşımı | Güncel kararlı sürümleri kontrol et |

**Sürüm politikası:** Buradaki kütüphane adları yönlendiricidir. Codex, mevcut Gradle/Kotlin/AGP ve bağımlılık uyumluluğunu incelemeden sürüm sabitlememeli veya framework taşıması yapmamalıdır.

### Önerilen sade klasör/sorumluluk sınırları

```text
app/                     # Manifest, DI başlangıcı, launcher girişleri, root navigation
core/model/              # İçerik modelleri, tipli hatalar, ortak sonuç tipleri
core/domain/             # Use case ve repository sözleşmeleri (veya tek core paketi)
data/                    # Demo katalog, repository implem., Room, DataStore
feature/catalog/         # Home / Movies / Series / Search / Details / My List
feature/player/          # Player ekranı, playback state, kontroller
feature/settings/        # Ayarlar, veri yönetimi
ui/tv/                   # TV navigation, D-pad/focus, TV'ye özel sayfa düzeni
ui/mobile/               # Phone/tablet navigation, touch/adaptive yerleşim
ui/common/               # Paylaşılan tema tokenları, görsel yardımcılar
# sonra gerektiğinde:
source-engine/            # Fetch/parse/normalize/cache; P1/P2
source-provider-*/        # Siteye özel ve yalnızca izinli provider adapter'ları
playback-resolver/        # Authorized playback çözümleme
remote-api/               # Opsiyonel servis entegrasyonu
platform-tizen/           # Ayrı Samsung istemcisi; P2 sonrası
```

Bu bir **mantıksal haritadır**, hemen açılacak Gradle modüllerinin kesin listesi değildir. Mevcut uygulama yapısı uygunsa paketlerle başla.

---

## 4. Domain veri modeli

Kaynak PDF'deki temel varlıklar korunur. Aşağıdaki model kavramsaldır; DB entity, network DTO ve domain nesneleri gerekirse ayrı tutulur.

| Varlık | Önemli alanlar | Kural |
|---|---|---|
| `Content` | `id`, `type: MOVIE/SERIES`, `title`, `originalTitle?`, `year?`, `overview?`, `posterUrl?`, `backdropUrl?`, `genres[]`, `runtime?` | Film/dizi üst kimliği |
| `Season` | `id`, `seriesId`, `number`, `title?`, `posterUrl?` | Diziye bağlı |
| `Episode` | `id`, `seasonId`, `number`, `title`, `duration?`, `stillUrl?` | Sezona bağlı |
| `Source` | `id`, `baseUrl`, `displayName`, `type`, `enabled`, `status`, `lastSyncAt?` | P1/P2'de kaynak bilgisi |
| `Availability` | `contentId/episodeId`, `sourceId`, `externalPageUrl`, `sourceContentId?`, `language?`, `qualityHint?` | Bir içerik birden fazla kaynakta olabilir |
| `PlaybackDescriptor` | `type: MP4/HLS/DASH`, `uri`, `headers?`, `expiresAt?`, `subtitleTracks[]`, `audioTracks[]` | Oynatma anında belirlenir |
| `WatchProgress` | `profileId/localUserId`, `contentId/episodeId`, `positionMs`, `durationMs`, `updatedAt` | Periyodik ve lifecycle anlarında saklanır |
| `Favorite` | `profileId/localUserId`, `contentId`, `createdAt` | Kaynak metadata yenilenirken kaybolmaz |

İlk aşamada **tek yerel profil** yeterli; model çoklu profile açık kalsın. Her içerik için sabit FilmHub ID üret; provider external ID'lerini ayrı sakla. `title + year` eşleşmesi otomatik kesin birleştirme için yeterli değildir. İçerik tanımını oynatma URL'sine bağlama.

### UI durum sözleşmeleri

- Katalog/detail: `Loading`, `Content`, `Empty`, `Error`, isteğe bağlı `OfflineWithLocalData`.
- Playback: `Idle`, `Resolving`, `Buffering`, `Playing`, `Paused`, `Ended`, `Error(type)`.
- Hata türleri en az: `NetworkError`, `UnsupportedFormat`, `AccessDenied`, `ExpiredUrl`, `Unknown`.
- Hata ile boş sonuç birbirine dönüştürülmez. Ağ hatası local demo içeriğini görünmez kılmamalı.
- UI'ya dış kaynağa özgü parser istisnaları / HTML nesneleri gönderilmez.

---

## 5. Bilgi mimarisi ve ekranlar

```text
APP START
  └─ Home
      ├─ İçerik kartı ──> Details ──> Play / Resume ──> Player
      ├─ Movies ──> Grid / Filter ──> Movie Details
      ├─ Series ──> Grid ──> Series Details ──> Season ──> Episode ──> Player
      ├─ Search ──> Results ──> Details
      ├─ My List ──> Details
      └─ Settings ──> Player / Language / Data / Sources (ileride)
```

### Ekran sözleşmeleri

| Ekran | İçerik | TV UX | Telefon/tablet UX |
|---|---|---|---|
| **Home** | Hero; Continue Watching; Newly Added; Popular Movies; Series; Genres | Yatay raflar ve D-pad focus | Dikey akış içinde touch-scroll raflar; tablette daha geniş grid/raf |
| **Movies / Series** | Başlık, poster grid, temel filtreler | D-pad ile grid | Uyarlanabilir sütun sayısı; filtre chip/menu; tablet geniş görünüm |
| **Search** | Metin arama, sonuçlar, empty state | TV IME ile erişim | Ekran klavyesi, arama eylemi ve sonuç listesi |
| **Details** | Backdrop, poster, açıklama, tür, süre, Play/Resume, Favorite | Büyük okunur layout, focus sırası | Telefondaki aksiyonlar parmak erişiminde; tablette geniş / gerekirse iki kolon |
| **Series Details** | Sezon seçimi, bölüm listesi | Kumanda ile sezon/bölüm | Dokunmatik sezon seçici ve scroll bölüm listesi |
| **Player** | Video, kontrol katmanı, timeline, altyazı/ses | Media tuşları + D-pad | Tap-to-reveal kontroller, seek; cihaz yönüne adaptasyon |
| **My List** | Favoriler, izleme durumu | Focusable raf/grid | Touch grid, ilerleme işaretleri |
| **Settings** | Uygulama, player, veri, dil/tema | D-pad reachable | Standart form/ayar kontrolleri |

### Home içerik rafları

1. Statik/sessiz hero (ilk sürümde otomatik trailer yok).
2. Kaldığın Yerden Devam Et — sadece ilerleme varsa.
3. Son Eklenen Filmler.
4. Popüler Filmler.
5. Diziler.
6. Tür bazlı raflar.

**Boş raf gösterme.** İçeriği yeterli değil diye sahte tekrarlarla doldurma. Resim yüklenemediğinde placeholder göster; layout zıplamasın. Demo katalog basit örnek veri sunar; uzak ağ çağrısı olmadan açılır.

### Platforma özel gezinme

- **TV:** Daraltılabilir sol menü; odaklanınca metinli. Menü: Ana Sayfa, Filmler, Diziler, Ara, Listem, Ayarlar. TV akışında büyük poster/kartlar, 1920×1080 tasarım referansı, safe-area.
- **Telefon:** Compact durumda altta navigation veya kullanım testinde daha uygun alternatif; içerik-first ve tek elle kullanılabilir düzen. Player tam ekran kullanılabilir.
- **Tablet:** Medium/expanded durumda navigation rail / gerekirse kalıcı drawer. Geniş görünümde daha fazla kart, uygun Details alanında iki sütun; split-screen daralınca compact'a in.
- Platformlar arasında **menü adı ve anlamsal navigasyon tutarlı** olmalı, piksel piksel aynı görünüm zorunlu değil.

---

## 6. TV D-pad, dokunmatik UX ve state-restoration

### TV kumanda davranışı (zorunlu)

- Sol/Sağ: Aynı yatay rafta sıralı geçiş.
- Yukarı/Aşağı: Mantıksal olarak en yakın komşu satıra/aksiyona geçiş.
- OK: Odaklı içerik veya aksiyonu çalıştır.
- Back: Önce dialog/overlay/menü kapanır, sonra önceki sayfa. Player'dan details'e döner.
- Play/Pause: Player içinde doğrudan aksiyon.
- Seek: Player içinde ileri/geri alma, zaman göstergesi.
- Odak belirgin çerçeve, kontrast ve ölçülü scale ile görünür; focus trap veya beklenmedik tam ekran sıçraması olamaz.
- Details → Back dönüşünde **aynı raf, aynı kart, aynı scroll** geri gelir. Ekran yeniden açıldığında ana sayfa en baştan kurulup odağı rastgele konuma taşımamalı.
- Ana ekrandan oynatma ideal olarak 2–3 OK basışında erişilir.

### Telefon ve tablet (zorunlu)

- Dokunma ile kart, düğme, sezon, bölüm, favori ve player kontrolleri çalışır; **TV'deki D-pad eylemi mobile'da tek erişim yolu olamaz**.
- Raflar yatay, sayfa dikey kaydırılabilir; dikey/yatay gesture çatışması kontrol edilir.
- Details → Back dönüşünde scroll konumu ve filtre/arama tercihi korunur; ekran dönüşü ve process recreation durumları için en azından uygun saveable state incelenir.
- Sistem geri hareketi / cihazın geri düğmesi player ve overlay akışıyla çelişmez; predictive back entegrasyonu mevcut SDK ile uyumluysa desteklenir.
- İnteraktif öğeler erişilebilir etiket ve touch hedefi kullanır; metin ölçeklendirmesi ve TalkBack temel akışları test edilir.
- Harici klavye/D-pad tablet/telefona bağlandığında temel ekranlar erişilebilir kalır.

---

## 7. Video oynatıcı

### Sorumluluk ayrımı

```text
Details / Episode
   → RequestPlayback use case
   → PlaybackResolver
   → PlaybackDescriptor
   → Player Engine (Media3)
   → TV veya Touch Player UI
```

- Resolver, **yalnızca izinli ve cihazın teknik olarak tüketebileceği** akış açıklamasını üretir; video kontrollerini yönetmez.
- Player oynatma/duraklatma, buffering, seek, ilerleme, ses/altyazı track seçimi ve hatalardan sorumludur.
- Tek kaynak varsa kaynak seçimi gösterme; gerçekten birden fazla uygun availability varsa gerektiğinde aç.
- İlerlemeyi periyodik, pause, ekran kapatma/uygulama yaşam döngüsü ve çıkış gibi anlamlı anlarda sakla. Resume başlangıç pozisyonunu doğrula; video sonuna yakın durumları makul yönet.
- Geçici URL süresi dolduğunda sadece yetkili resolver üzerinden sınırlı tekrar dene. Sonsuz retry ve aynı hatayı gizleme yok.
- Altyazı/ses seçeneklerini yalnızca var olduklarında göster.
- MP4, HLS, DASH desteği akış, DRM ve cihaz codec yeteneklerine bağlıdır; her çözünürlük/HDR/codec kesin çalışır iddiası yok.
- TV'de kontroller video sırasında otomatik gizlenip kumanda etkileşiminde geri gelir. Mobil/tablette tap ile görünür, seek ve geri davranışı dokunmatik uyumlu olur.
- Çalma devam ederken ekran yönü/pencere değişimi gereksiz yeniden başlatmaya yol açmamalı; ilk aşamada mümkün olan kapsam raporlanır.
- PiP, medya bildirimleri, arka planda oynatma ve cast **P0 için varsayılan zorunluluk değildir**; gerekirse ayrıca planlanır. Medya oturumunun Android platform kurallarıyla uyumu değerlendirilir.

### Player hata metinleri

| Durum | Beklenen davranış |
|---|---|
| Buffering | Kullanıcıya oynatma bekleme göstergesi |
| Expired URL | Uygunsa sınırlı yeniden çözümleme, yoksa anlaşılır hata |
| Unsupported Format | Cihaz/format uyumsuzluğunu bildir, geri dönme yolu ver |
| Network Error | Tekrar dene veya geri dön; offline katalog etkilenmesin |
| Access Denied | Erişim hakkı yok mesajı; kontrolleri aşmaya çalışma |

---

## 8. Source Engine — P1/P2 genişleme noktası

**P0'da scraper veya server geliştirmeye başlama.** Mimari, bunları sonra ekleyebilecek kadar ayrışmış olmalı.

### Provider sözleşmeleri (kavramsal)

| İşlem | Sorumluluk |
|---|---|
| `discover()` | Film/dizi keşfi, sayfalama, yeni kayıtlar |
| `getDetails()` | Metadata, açıklama, görseller |
| `getSeasons()` / `getEpisodes()` | Dizi hiyerarşisi |
| `resolvePlayback()` | Oynatma anında **izinli** descriptor |
| `healthCheck()` | Erişilebilirlik ve format/hata durumu |

```text
Katalog:  URL onayı → Fetch → Parse → Normalize → Dedupe adayı → Cache/DB → UI
Oynatma: RequestPlayback → Resolve → Validate → Play
```

- Resmi API olmaması, **izin verilen** katalog metadata erişimini her zaman imkânsız yapmaz; ancak rastgele web URL'si girilince oynatılabilir video çözüleceği varsayılmaz.
- Siteye özgü adapter gerekebilir; kaynağın şartları ve yayın hakları gözetilir.
- P1: Önce **tek onaylı provider adapter** ile kavram doğrulama.
- P2: Uzun tarama, JS ağırlıklı sayfalar, ortak çoklu cihaz veri akışı veya Tizen istemcisi gerekiyorsa server seçeneklerini değerlendir.
- Güvenlik: URL/domain allowlist, localhost ve özel ağ erişim engeli (SSRF), redirect doğrulama, derinlik/boyut/süre/rate limit, veri doğrulama; kimlik doğrulama/DRM/paywall atlatma yok.

---

## 9. Aşamalı geliştirme yol haritası

PDF'deki M0–M6 fazlarını korur, **telefon/tablet desteğini P0'a dahil edecek şekilde** revize eder.

| Faz | Yapılacak iş | Bitti sayma koşulu |
|---|---|---|
| **M0 — Repo inceleme** | Dosya/ekran haritası, teknoloji envanteri, boşluk analizi, az değişiklikli yol haritası | Kod ve risk raporu; plansız refactor yok |
| **M1 — Cross-device shell** | TV + telefon + tablet app entry; Home, Movies, Series, Search, Details, Settings; demo katalog; cihaz uyumlu navigation | Üç cihazda katalog ekranları erişilebilir, TV D-pad ve touch akışları çalışır |
| **M2 — Player** | Media3, lisanslı/örnek MP4/HLS, player ekranları, seek/pause/back, anlaşılır hatalar | TV kumandası ve mobil/tablet touch ile oynatma tamam; geri dönüş tutarlı |
| **M3 — Kullanıcı durumu** | Room/DataStore, favoriler, progress, TV focus restore, mobil scroll restore | Uygulama kapanıp açılınca tercihler ve ilerleme korunur |
| **M4 — İlk provider** | Kaynak sözleşmesi, bir onaylı provider adaptörü, katalog senkronizasyonu | Katalog UI değişmeden kaynak değiştirilebilir |
| **M5 — Ölçekleme** | Çoklu kaynak, geliştirilmiş arama, cache, gerekirse API ve yönetim | Bir kaynağın hatası diğerlerini veya yerel kataloğu bozmaz |
| **M6 — Samsung Tizen (ayrı proje)** | Ortak iş sözleşmeleriyle Samsung istemci | Tizen'e uygun TV UX ve player ayrı doğrulanır |

> **Uygulama sırası notu:** M1 ile M2'nin bir kısmı paralel geliştirilebilir; ancak P0 kabulü için TV/telefon/tablet temel akışlarının hepsi çalışmalıdır. Tek seferde dev dönüşüm yerine küçük, derlenebilir adımlarla ilerle.

### P0 teslim kapsamı — asgari senaryolar

**Ortak:**
- [ ] Demo katalog internet yokken açılıyor, film/dizi detayı erişilebilir.
- [ ] Film/dizi ayrımı doğru; dizide sezon/bölüm seçilebiliyor.
- [ ] Play/Resume en az bir açıkça izinli örnek MP4/HLS ile çalışıyor.
- [ ] Favori ve ilerleme uygulama yeniden açıldığında korunuyor.
- [ ] Loading/Empty/Error/Offline senaryoları kırık ekran oluşturmuyor.
- [ ] Provider/scraper/API eksikliği P0'ı engellemiyor.
- [ ] UI veri kaynağı ve player engine somut ayrıntılarına bağımlı değil.

**Android TV / Google TV:**
- [ ] TV launcher'da görünüyor; uzaktan kumanda ile açılıyor.
- [ ] Home/Movies/Series/Search/Details/Player/My List/Settings ekranları tamamen D-pad ile erişilebilir.
- [ ] Hiçbir UI kontrolü focus trap oluşturmuyor; focus görsel olarak belirgin.
- [ ] Details → Back sonrasında aynı raf, kart ve scroll/focus korunuyor.
- [ ] Play/Pause/seek/Back fiziksel medya ve D-pad tuşlarıyla çalışıyor.

**Android telefon:**
- [ ] Telefon launcher'da görünüyor, touch ile çalışıyor.
- [ ] Portrait ve landscape katalog düzenleri taşma/üst üste binme olmadan açılıyor.
- [ ] Alt/uygun navigation, klavyeyle arama, kart tıklama ve sezon/bölüm seçimi çalışıyor.
- [ ] Video kontrolleri dokunarak açılıyor; seek ve sistem Back çalışıyor.
- [ ] Details geri dönüşünde katalog scroll/filtre bağlamı korunuyor.

**Android tablet:**
- [ ] Portrait ve landscape genişliklerde grid/nav rail veya uygun adaptive yapı düzgün.
- [ ] Geniş ekranda gereksiz telefon ölçeklemesi yok; kart sütunları ve detay kullanışlı.
- [ ] Split-screen veya pencere daralmasında layout yeniden akıyor, state gereksiz kaybolmuyor.
- [ ] Touch akışları, arama, bölüm seçme, oynatma, Back ve scroll korunuyor.

---

## 10. Manuel test matrisi

| ID | Adımlar | TV | Telefon | Tablet | Beklenen sonuç |
|---|---|:---:|:---:|:---:|---|
| T01 | Açılış → Home → Movies/Series → Details | ✓ | ✓ | ✓ | İçerik ve görseller/placeholder görünür |
| T02 | Home'da 2. raf 5. kart → Details → Back | ✓ | ✓ | ✓ | TV aynı focus; mobile aynı scroll/selection |
| T03 | Series → Season değiştir → Episode → Player | ✓ | ✓ | ✓ | Doğru bölüm oynar |
| T04 | Player → Pause → Seek → Back | ✓ | ✓ | ✓ | Tuş/touch eylemleri doğru çalışır |
| T05 | İnterneti kes → Home, My List, Settings | ✓ | ✓ | ✓ | Yerel katalog ve navigation çalışmaya devam eder |
| T06 | Hatalı/unsupported izinli test akışı aç | ✓ | ✓ | ✓ | Anlaşılır hata + geri yolu |
| T07 | Favori ekle, ilerleme kaydet → app kapat/aç | ✓ | ✓ | ✓ | Kalıcı durum geri gelir |
| T08 | Arama yap → detay → geri dön | ✓ | ✓ | ✓ | Arama sonucu / input state korunur |
| T09 | Kontrol erişimi, çok uzun başlık, poster yok | ✓ | ✓ | ✓ | Taşma/trap yok, placeholder var |
| T10 | Ekran döndür, pencere daralt/genişlet | — | ✓ | ✓ | Responsive layout, state korunur |
| T11 | Harici klavye/D-pad ile gezinme | ✓ | Ops. | Ops. | Desteklenen input'ta focus görünür |
| T12 | Erişilebilirlik: etiketler, font scale, touch hedefi | Nitel | ✓ | ✓ | Temel kontroller erişilebilir |

**Test önceliği:** Gerçek TV kumandası ve TV emulator; küçük Android telefon emulator; 7–11 inç civarı tablet emulator; gerektiğinde gerçek cihaz. Ekran ölçüleri/Android sürümleri repo uyumluluğuna göre netleştirilir. Derlemeyen veya test edilemeyen durumu "başarılı" olarak raporlama.

### Örnek senaryo ayrıntıları

- **TV odak:** Home → 2. raf 5. kart → Details → Back → aynı kart focus ve aynı yatay scroll.
- **TV dizi:** Series → detail → sezon değiştir → bölüm seç → player → Pause/Seek/Back.
- **Telefon:** Search → klavyeyle başlık ara → Details → Favorite → Back; önceki arama ve scroll korunur.
- **Tablet:** Home landscape → Details → dön/split-screen → aynı içerik ve seçili bağlam korunur.
- **Çevrimdışı:** Wi-Fi kapalıyken demo katalog ve ayarlar çalışır; oynatılamayan ağ akışı doğru uyarılır.

---

## 11. Codex uygulama kuralları ve teslim standardı

### Kod değiştirme ilkeleri

1. **Önce incele.** Mevcut `build.gradle(.kts)`, `settings.gradle`, Android manifest, navigation, feature paketleri ve player altyapısını doğrula.
2. Mevcut çalışan kodu koru. Önerilen klasör yapısı ile birebir eşleme zorunlu değildir.
3. Değişiklikleri bağımsız, küçük, derlenebilir adımlarla uygula; her adımın amacını yaz.
4. TV focus desteğini kolaylık olsun diye kaldırma. Mobil touch'ı TV scroll modeline kilitleme.
5. Kod içinde sabit provider/site bağımlılığı ve varsayılan DRM atlatma davranışı kurma.
6. Lisanslı/örnek test medyasının URL'si, lisansı ve ağ gereksinimi hakkında doğru bilgi ver. Demo metadatası ve demo stream'i birbirine karıştırma.
7. Başlangıç P0'ı backend bağımsız tut; placeholder ile çalışan kısımları gerçek çalışan player'dan ayırıp raporla.
8. Android/Kotlin/Gradle uyumluluğunu doğrula; gerekmeden major upgrade, DI/Navigation değişikliği yapma.
9. Her kapsam için minimum test ekle veya uygulanabilir manuel test adımlarını belirt; mümkünse ViewModel/use case testleri yaz.
10. Riskli kararlar (tek APK mı, ayrı flavor mı, UI paylaşım seviyesi, migration) için **trade-off ve öneri sun**, kanıt olmadan dayatma.

### Her uygulama adımının raporu

Her değişiklik turunda şu yapıyı kullan:

```markdown
## Yapılan iş
- ...

## Değiştirilen dosyalar
- `path/to/file`: neden değişti?

## Mimari gerekçe
- ...

## Platform doğrulaması
- TV: çalıştırıldı / derlendi / doğrulanamadı + neden
- Telefon: ...
- Tablet: ...

## Test ve derleme
- Çalıştırılan komutlar:
- Sonuçlar:
- Manuel test:

## Açık sorunlar / bir sonraki küçük adım
- ...
```

Bir komut çalıştırılmadıysa çalıştırılmış gibi yazma; emulator veya gerçek cihaz yoksa **doğrulanamadı** de.

---

## 12. Açık tasarım kararları — varsayılan öneri

| Başlık | Varsayılan öneri | Ne zaman yeniden değerlendirilmeli? |
|---|---|---|
| Çoklu platform | Aynı Android kod tabanı; platforma uygun TV ve touch UI katmanı | Mevcut repo/manifest engelleri veya farklı dağıtım ihtiyacı varsa |
| Katalog UX | Netflix benzeri içerik-first, sadece gerektiğinde source selection | Gerçek kullanıcı testi aksini gösterirse |
| İlk katalog | Yerel demo içerik | P1 approved provider hazır olduğunda |
| Kimlik | Tek yerel profil | Hesap/çoklu kullanıcı ihtiyacı onaylanırsa |
| Tema | Koyu zemin, kontrollü vurgu rengi, TV'de kuvvetli focus | Marka tasarımı geldiğinde |
| TV navigation | Daraltılabilir sol menü | D-pad test sonucu sorun gösterirse |
| Telefon navigation | Compact bottom navigation / eşdeğer uygun çözüm | Kullanılabilirlik/sekme sayısı değişirse |
| Tablet navigation | Rail, geniş durumda uygun drawer/iki kolon | Çoklu pencere ve gerçek cihaz deneyimlerine göre |
| Player | Media3, tek playback domain sözleşmesi, cihaza özgü kontroller | DRM/lisanslı provider/arka plan gereksinimi doğarsa |
| URL/site yönetimi | P1/P2, TV'de ileride QR/web girişi | Provider ihtiyacı oluştuğunda |
| Samsung Tizen | Ayrı istemci; ortak API/domain sözleşme anlayışı | Android P0 tamamlandıktan sonra |

### Bu belgede kaynaktan yapılan genişletmeler

- **PDF'den korunanlar:** Ürün vizyonu, veri kaynağından bağımsız mimari, domain varlıkları, TV D-pad/focus ilkeleri, demo-first yaklaşımı, Media3 oynatıcı ayrımı, Source Engine güvenlik sınırları, M0–M6 faz mantığı ve ilk Codex repo-analizi brifi.
- **Bu MD sürümünde yeni eklenenler:** Android telefon/tablet P0 desteği, responsive window-size düzenler, mobil bottom navigation, tablet rail/iki panel önerisi, touch/gesture/IME sözleşmesi, orientation/split-screen davranışı, platform matrisi ve üç platform için kabul testleri.
- **Henüz kanıtlanmayanlar:** Gerçek repo mimarisi, kullanılan bağımlılık sürümleri, mevcut player'ın çalışırlığı, test cihazları, API minSdk/targetSdk sınırları ve Android launcher/manifest uyumluluğu. Bunları Codex analiz etmelidir.

---

## 13. Codex'e doğrudan verilecek başlangıç prompt'u

> Mevcut FilmHub Android repository'mi incele. Kök dizinde bulunan `FilmHub_Codex_Android_TV_Tablet_Telefon_Blueprint.md` dosyasını mimari ve ürün hedefi olarak oku. Hedef artık yalnızca Android TV değil; **Android TV / Google TV, Android telefon ve Android tablet** için tek tutarlı ürün geliştirmek. TV'de D-pad/focus, telefon ve tablette touch/adaptive UI zorunlu; core/domain/data/player sözleşmeleri ortak olmalı.
>
> **İlk aşamada kod değiştirme.** Önce dosya/bağımlılık/manifest/navigasyon/player analizini yap; mevcut çalışan kodu ve eksikleri belirt; PDF'den türetilmiş blueprint ile farkları ve üç cihaz için düşük riskli M1/M2 planını dosya düzeyinde öner. Henüz scraper, source-provider, kendi API'miz veya Samsung Tizen geliştirme. Gereksiz büyük refactor önermeden ilerle. Planı onaylamamı bekle. Sonraki uygulama turlarında değişen dosyaları, mimari gerekçeyi, build/test sonuçlarını ve TV/telefon/tablet doğrulama durumunu ayrı ayrı raporla.

**Belge sonu.**
