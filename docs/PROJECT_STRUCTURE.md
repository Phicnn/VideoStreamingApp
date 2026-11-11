# Proje yapısı ve mimari başvuru

Bu belge **mimari başvuru**dur: yapı, katmanlar ve sözleşmeler. Tarihsel gelişim kayıtları,
tamamlanmış uygulama raporları ve eski kabul notları `docs/archive/` altındadır ve burada tekrar
edilmez. Görev için yalnız ilgili bölümü okuyun.

- Güncel kısıtlar ve doğrulama durumu: `docs/CURRENT_STATE.md`
- Açık doğrulama kalemleri: `docs/VALIDATION_BACKLOG.md`
- Tarihsel kayıt dizini: `docs/archive/INDEX.md`

## 1. Uygulama ve modül yapısı

Tek Gradle modülü: `:app` (uygulama kimliği `com.yourname.app`, etiket `FilmHub`). Ayrı modül, Compose,
Hilt veya çoklu flavor yok. View Binding + XML kullanılır; Kotlin 1.9.22, AGP 8.2.2, Gradle wrapper
8.2.1, `compileSdk/targetSdk = 34`, `minSdk = 24`, Java/Kotlin hedefi 1.8.

Paketler (`app/src/main/java/com/yourname/app/`):

| Paket | Sorumluluk |
| --- | --- |
| `data/catalog` | Kaynak modeli/servisi, kayıt defteri, içerik kimliği, ana sayfa rafları |
| `data/playability` | Oynatılabilirlik doğrulaması, kanıt deposu, TTL, koordinatör |
| `data/archive` | Archive kataloğu, detay/progress/snapshot depoları, M3U, Tilvids, görsel yükleyici |
| `data/tmdb` | İsteğe bağlı TMDB zenginleştirme istemcisi ve deposu |
| `data/model` | Mevcut medya/sezon/bölüm modelleri |
| `database` | Room veritabanı ve izleme geçmişi |
| `player` | Media3 sarmalayıcı ve parça (ses/altyazı) denetimleri |
| `scraper` | Jsoup/WebView tabanlı içerik çözümleyici ve akış çözücü |
| `ui` | Kök ekranlar, kaynak yönetimi/sonuçları, oynatıcı, ayarlar, ortak adaptörler |
| `ui/catalog` | Ana sayfa, bölümler, kaynak rafları, arama, doğrulanmış katalog |
| `ui/archive` | Arşiv kataloğu, detay, listem, oynatıcı, kart görselleri, niyet sabitleri |

## 2. Katmanlar ve veri akışı

```text
SourceRegistryStore (kayıtlı/etkin kaynaklar)
        │  HomeSources.fromUrl / load  (Archive · Tilvids · M3U · HLS)
        ▼
HomeSourceItem (kimlik + başlık + görsel + oynatma URL'i)
        │  PlayabilityCoordinator.probe (gerçek akış denemesi)
        ▼
PlayabilityRecord (VERIFIED / FAILED + kanıt türü + TTL)
        │  filtre: yalnız tazelenmiş VERIFIED
        ▼
Doğrulanmış katalog (VerifiedCatalogue) → Ana sayfa Keşfet satırı / bölüm grid'leri
        │
        ├── Archive satırı → ArchiveDetailsActivity → ArchivePlayerActivity
        └── diğer satır    → ortak oynatıcı (stream intent)
```

Kural: **yalnız güncel olarak doğrulanmış oynatılabilir içerik "oynatılabilir" olarak sunulur.**
Metadata hiçbir zaman oynatılabilirlik kanıtı sayılmaz; kanıt TTL'i dolar veya kaynak devre dışı
kalırsa satır/etiket düşer.

## 3. Kaynak yönetimi ve kayıt defteri

- `SourceAnalyzer` bir URL'yi çözümler: Archive ayrıntı/kanal, Tilvids, M3U/M3U8, doğrudan akış.
- `SourceRegistryStore`: onaylı kaynakların kalıcı kaydı; ekleme/kaldırma `Result` döndürür, kısmi
  yazma kabul edilmez. `SavedArchiveSourceStore` Archive kısayolunun kaydını tutar.
- `SourceManagementActivity`: Kaynaklar ekranının sahibi. İki düzen varyantı vardır: taban
  `activity_source_management.xml` telefon (<600 dp; başlık/açıklama altında tam genişlikte
  `+ Kaynak Ekle`) ve `layout-w600dp/activity_source_management.xml` tablet/TV (geniş başlık satırı,
  sağda ekle düğmesi). Her iki varyant aynı binding kimliklerini korur; geri/başlık/açıklama, dinamik
  `Tümü/Etkin/Devre Dışı` filtreleri, `sourceRegistryList` RecyclerView ve ince `sourceRegistryFooter`
  ortaktır. Analiz/onay/kaldırma semantiği eski formdan korunur; otomatik kayıt yoktur.
  Ekran döndürmede `onPause`/`onSaveInstanceState` durumu yakalar; yeniden oluşturulan Activity filtreyi,
  liste kaydırma konumunu, odaklanan kart eylemini ve açık ekle/menü/detay/kaldırma diyaloğunu geri yükler
  (`restoreScroll`, `restoreFocusKey`, `restoreDialog*`).
- `SourceRegistryAdapter` + `item_source_registry.xml` (`layout-w600dp` varyantı etiketli eylemler):
  kartı tür rozeti, host, durum satırı ve `İçeriği Gör` / `⋯` eylemleriyle çizer. Host gösterilir,
  sorgu parametreleri gösterilmez; "Oynatma kontrol edilmedi" metni değişmez.
- Diyaloglar ayrı layout'lardadır: `dialog_source_add.xml` (URL, tür ipucu, analiz/onay, ilerleme),
  `dialog_source_menu.xml` (Yeniden Analiz Et · Kaynak Detayları · Devre Dışı/Etkinleştir · Kaydı
  Kaldır) ve `dialog_source_details.xml` (sağ panel). Kaldırma onayı `AlertDialog` ile yapılır.
- **Odak mekanizması:** `SourceManagementActivity.dispatchKeyEvent` dikey D-pad'i sahiplenir —
  header'dan Aşağı ilk kartı açar (`focusFirstCard`), kartlar arası `moveBetweenCards` + `focusCard`
  `scrollToPosition` ile otomatik kaydırır. Menü/ekle/detay `Dialog` pencerelerdir; Back kapanışta
  `focusBeforeDialog` (yoksa `+ Kaynak Ekle`) odağı geri alır, `restoreActivityFocus` touch modunda
  `requestFocusFromTouch` kullanır. Ölçüler `values/source_management_dimens.xml`,
  `values-television` (kısa TV) ve `values-h720dp-television` (1080p) ile ölçeklenir.
- `SourceResultsActivity`: kaynak sayfası/oynatma listesi; kart seçimi çözümleme sonrası oynatıcıyı açar,
  girişte otomatik oynatma yoktur. `SubmittedUrlHistoryStore` yalnız kullanıcı onaylı URL geçmişini tutar.

## 4. Ana sayfa ve katalog yüzeyi

- `HomeSources`: en fazla 10 kaynak, kaynak başına 400 öğelik pencere; Archive en fazla 20 sayfa,
  Tilvids 5 sayfa. Ortak katalog doğrulama grubu 20, son tarih 8 sn.
- `HomeSourceShelves`: eski kaynak rafı bileşeni; güncel ana sayfa tarafından oluşturulmaz.
- `VerifiedCatalogue`: Keşfet/Filmler/Diziler ortak doğrulanmış listesi; ilk yükleme sonrası açık
  kullanıcı eylemiyle `loadMore` ve `HomeSources.loadPage` üzerinden sayfalama. Sağlayıcı sınırları,
  sayfalar arası kimlik tekilleştirme, iptal/hata sonrası yeniden deneme ve TTL budaması bu katmandadır.
  Satırın hash'li token'ı ve kaynak kimliği yönlendirmede korunur; kartta yalnız başlık görünür.
- `CatalogHomeActivity`: ilk katalog yüklemesini tek lifecycle işiyle yönetir; yükleniyor/boş/grid
  durumları ayrıdır. Daha fazla oku mevcut ağırlıklı grid'in kardeşidir; eklemede görünür konum/odak korunur.
  Etkin kaynak listesi/revizyonu değişince ortak katalog yeniden yüklenir. Bölüm içi başlık araması
  kaldırılmıştır; TMDB tür çipleri yerel filtreler, ortak arama ayrı `SourceSearchActivity` hedefindedir.
  `HomePosterCard`, ana sayfanın kompakt afiş boyutlarını diğer grid'lerden ayrı tutar.
- `CatalogGenreControls`: gerçek türler için kararlı anahtarlı kısa çip satırı ve sağda modal tür paneli;
  seçili tür kırmızı, kumanda odağı beyaz çerçeveyle ayrılır. `CatalogSectionState.genreId` bölüm bazında
  seçimi saklar; panel Geri ile kapanır ve odağı açan düğmeye verir, duruşta kapatılır.
  Keşfet/Filmler/Diziler TV grid'i altı sütun kullanır; `M3uCatalogAdapter` yalnız katalog grid'lerinde
  `CatalogPosterImageView` ölçümünü 2:3 oranına geçirir. Diğer kart çağrıları yerel ImageView ölçümünü kullanır.
- Keşfet'in Tümü/Filmler/Diziler kontrolleri sayfa içinde `CatalogSectionState.kind` ile yerel tür
  kapısı uygular; ayrı ray hedeflerine geçmez. **"Tür seç" + çip satırı + sabit "Tüm türler ›" +
  "İçerikler" özeti artık Keşfet, Filmler ve Diziler'de ortaktır** (10.11.2026); seçim bölüm bazlıdır.
  Kısa TV'de çipler kompakt ölçekte (28 dp/13 sp) ve taşma düğmesi sağa sabittir; bölüm sayfasında tür
  satırının alt boşluğu sıfırlanır, böylece "İçerikler" Keşfet'teki sıkılıkta kalır. Ayrı temizleme
  eylemi yoktur; iki Tümü seçeneği kendi filtresini sıfırlar. Başlık arama simgesi mevcut ortak aramaya
  gider ve dönüş odağını saklar. Keşfet/Filmler/Diziler TV'de altı 2:3 afiş kullanır.
  Aktif/odaklı seçimin korunması asenkron metadata güncellemelerinden ayrıdır; çip sırası seçim
  değişince bozulmaz (aktif çipin genişliği ayrılır, en fazla altı çip).
  Tüm türler odağı açık dolgu/koyu yazı/beyaz çerçeveyle ayrıca belirtilir; yerel ve AppCompat
  arka plan tint'i bu durum seçicisini maskelemez. Normal türlerin kırmızı seçim stili değişmez.
- `CatalogSection`: bölüm → `ContentKind` kapısı (Filmler = MOVIE, Diziler = SERIES, Keşfet = tümü).
  Sağlayıcı SERIES üretmediği için Diziler dürüstçe boştur.
- `SourceSearchActivity`: yerel pencere araması + kullanıcı eylemiyle katalog araması, sayfalama,
  kaynak başına hash'li çip filtresi; tuş başına ağ isteği yok.

## 5. Arşiv (Archive) alt sistemi

- `ArchiveRepository`: arama/sayfalama (`title:(...)` sorgusu, enjeksiyona kapalı üretim), detay çekme.
- `ArchiveCatalogActivity`: başlık/yıl/sıralama filtreleri, TV'de daraltılabilir panel, sonsuz listeleme.
- `ArchiveDetailsActivity`: sinematik yerleşim (kapak, arka plan, başlık, eylemler, tür çipleri, tek
  açılır özet), dürüst kaynak satırı, favori ve ilerleme. Yalnız sabit `EXTRA_ARCHIVE_IDENTIFIER` taşır.
- `ArchiveMyListActivity`: favori posterleri, yerel başlık filtresi, soğuk başlangıçta poster odağı.
- `ArchiveThumbnailLoader` + `ArchiveCardImages`: sınırlı, iptal edilebilir görsel yükleme; kart
  yeniden bağlanınca eski görsel yazılmaz.
- `ArchiveProgressStore` / `ArchiveDetailsSnapshotStore`: izleme ilerlemesi ve detay anlık görüntüsü.

## 6. Oynatıcı ve medya

- `ArchivePlayerActivity`: tek oynatma yüzeyi; başlangıç odağı yüzeyde, hata durumunda eylemlerde.
  Alt denetimler, tam ekran/çerçeve modu, ilerleme kaydı.
- `VideoPlayerActivity`: URL akışı ve PiP yolu.
- `ExoPlayerManager`: Media3 örneği yaşam döngüsü; `PlayerTrackControls`: bağlantılı (ortalanmamış),
  yarı saydam parça menüsü; kumandayla yüzeyden AŞAĞI/YUKARI denetim satırını açar ve parça menüsüne
  erişilir, oynat/duraklat üzerinde YUKARI yüzeye döner; seçimler normal arka plan dönüşünde, Activity yeniden oluşturulduğunda ve
  süreç ölümünden dönüşte korunur (kaydedilmiş örnek durum); kaydedilmiş durumu olmayan soğuk açılışta
  akış varsayılanlarıyla başlar.
- Parça seçimiyle gerçek medya değişikliği cihazda doğrulanmış değildir (bkz. backlog).
- `PlayerTrackControls` altyazı sayfası özel paneldir: Kapalı/Otomatik/gömülü izler/indirilen dosya,
  `Altyazı Ara` (mevcut `ExternalSubtitleActions` araması), Küçük/Orta/Büyük ve Siyah/Şeffaf
  segmented satırları. Ses/kalite sayfaları önceki `TrackSelectionView` akışını korur.
- `SubtitleAppearance.kt`: `SubtitleFontSize` (oynatıcı yüksekliğine oran), `SubtitleBackground`,
  `SubtitlePreferences` (`player_subtitle_settings`) ve `SubtitleUiActions` köprüsü.
  `ArchivePlayerActivity` tercihi `PlayerView.subtitleView` üzerine uygular (tam ekranda aynı görünüm);
  boyut 14–44 dp aralığına kenetlenir, 24 dp yatay güvenli boşluk eklenir ve alt pay 0.03'e indirilerek
  cue görüntünün altına yakın konumlanır; oynatıcı yerleşimi değişince yeniden uygulanır. İndirilen altyazının etiketi
  `ArchiveSubtitleState.externalLabel` içinde tutulur ve Kapalı/Otomatik seçiminde
  `removeExternalSubtitle` ile indirilmiş iz ve override temizlenir.
- Yerel Wyzie altyazı servisi `node tools/wyzie-proxy/server.mjs` ile başlatılır (Node.js 20+).
  Yalnız `127.0.0.1:8787` üzerinde dinler. `WYZIE_API_KEY` süreç ortamından veya Git tarafından yok sayılan
  `local.properties` dosyasından okunur. TMDB film kimliğiyle yapılan Türkçe aramada dönen imzalı
  bağlantılar sunucuda tutulur. İstemci süreli bir kimlikle yalnız seçtiği SRT/WebVTT dosyasını alır.
- `local.properties` içindeki `WYZIE_LOCAL_SUBTITLES=true` ayarı, debug derlemesinde emülatörün
  `10.0.2.2:8787` üzerinden yerel servise erişmesini sağlar. Oynatıcı varsa Archive detayının doğruladığı
  TMDB kimliğini kullanır. İzlemeye devam et akışında kimliği, Altyazı ara seçildiğinde mevcut Archive
  başlığı ve yılıyla eşleştirir. Başarılı eşleşme oynatma oturumunda saklanır. Arama yalnızca Türkçedir.
- Seçilen metin bellekte tutulur ve mevcut konum ve oynatma durumuyla Media3'e eklenir. Seçim
  ekran yeniden oluşturulduğunda korunur. Wyzie araması yerel debug emülatörüyle sınırlıdır.
- M3U sağlayıcısı, Türkçe altyazı için `filmhub-content-type="movie"` ile tek bir `filmhub-tmdb-id`
  veya `filmhub-imdb-id` sunabilir. `filmhub-content-type="episode"` için bu kimlik diziye ait olmalı,
  `filmhub-season` ve `filmhub-episode` birlikte verilmelidir. Bu alanlar `#EXTINF` satırında, başlıktan
  önce yer alır. Kaynakta altyazı kimliği yoksa gömülü altyazılar oynatıcıdan seçilebilir.

```m3u
#EXTM3U
#EXTINF:-1 tvg-id="film-42" filmhub-content-type="movie" filmhub-tmdb-id="42",Film
https://example.com/film.mp4
#EXTINF:-1 tvg-id="show-s1e2" filmhub-content-type="episode" filmhub-imdb-id="tt0944947" filmhub-season="1" filmhub-episode="2",Bölüm 2
https://example.com/episode-2.mp4
```

- İzlemeye devam et, etkin Tilvids/M3U kaynaklarındaki ileri sarılabilir ve canlı olmayan içerikleri
  kaydeder. Tilvids UUID, M3U liste içinde benzersiz `tvg-id` kullanır. Bölümler ayrı kimlik taşır.
  `SourceProgressStore` kaynak anahtarının özetini, öğe kimliğini ve izleme konumunu saklar. Oynatıcı
  devam ederken adresi kaynaktan yeniden çözer. Ana sayfada son izlenen 10 kaynak kaydı mevcut Archive
  kayıtlarıyla aynı raftadır. M3U altyazı araması, devam kaydından bağımsızdır.

## 7. TMDB zenginleştirme (isteğe bağlı)

- `TmdbClient`/`TmdbRepository`/`TmdbMovie`: Bearer read-token tercih, API anahtarı alternatif;
  yapılandırma yoksa tamamen etkisiz.
- Archive detay eşleşmesi **normalize başlık + bilinen yıl** ile benzersiz olmalıdır; sonuç detay
  kimliği/başlık/yıl ile yeniden doğrulanır. `PosterEnricher`, katalog/Listem kapakları ve bölüm türleri
  için de film araması kullanır; yıl yoksa tek kesin başlık eşleşmesini kabul eder, yoksa kaynak görseli kalır.
  İlk zenginleştirme grubu 8 öğedir; bölüm türleri arka planda tamamlanır. Odaklanan afiş arka planı renklendirir.
- `PosterEnricher` örneği eşleşmeleri/sonuçsuz aramaları bellekte tutar. Kalıcı TMDB önbelleği, diziye
  özel TMDB eşleştirmesi ve kimlik göçü yoktur. Kaynak kimliği/oynatılabilirlik her zaman otoritedir.
- Kimlik bilgileri yalnız yok sayılan `local.properties` içinde; loglanmaz.

## 8. Depolama ve önbellek

- Room (`AppDatabase`, `WatchHistoryDao`): izleme geçmişi; şema/dependency değişikliği yok.
- `ArchiveProgressStore`: `archive:<identifier>` anahtarıyla ilerleme; tamamlanınca temizlenir.
- `PlayabilityEvidenceStore`: sürümlü `AtomicFile` (≤512 kayıt / 128 KiB), süreç yeniden başlasa da
  tazelik korunur; `PlayabilityStore` bellek içi LRU (512), budamada FAILED korunur.
- `CatalogIndexStore`, `ArchiveDetailsSnapshotStore`, `SubmittedUrlHistoryStore`: küçük, sınırlı yerel
  depolar. Görsel önbelleği 4 MiB sınırlıdır.

## 9. Ağ ve sağlayıcı entegrasyonu

- Archive: `advancedsearch.php` (JSON) + `metadata` + `services/img`; yalnız HTTPS, sabit host.
- Tilvids: PeerTube API (`/api/v1/search/videos`, `/api/v1/videos/{uuid}`).
- M3U/HLS: `M3uCatalogRepository` — quote-aware `#EXTINF`, göreli URL'ler, sonlu yönlendirme, HTTPS
  düşürmeme, 30 sn son tarih, ~2 MiB/2000 kayıt sınırı. `.mpd` (DASH) desteklenmez.
- `scraper`: Jsoup/WebView çözümleyiciler; her istek iptal edilebilir ve sonlu zaman aşımına sahiptir.

## 10. Gezinme ve arayüz yapısı

- Yedi hedef: Ana Sayfa · Keşfet · Filmler · Diziler · Listem · Kaynaklar · Ara; altta sabitlenmiş
  Ayarlar dişlisi. TV rayı dinamiktir: içerikte64dp ikon şeridi, içerik sınırında SOL ile176dp marka/
  etiketler; YUKARI/AŞAĞI içerikten rayı açmaz. İlk odak görünür içerikte kurulur. Ana sayfa içerik
  odaklıdır (İzlemeye devam et · Keşfet · Listem satırı); kaynak
  başına raflar ve kaynak kartı ana sayfadan kaldırılmıştır. Dokunmayla odaklanan bir satır eylemi
  (ör. katalog More oku) için AŞAĞI, `handleHomeDpad` içinde sahiplenilir: bir sonraki satırın ilk
  kartına iner; navigasyon rayına sarmaz. `focusFirstCard` touch modunda `requestFocusFromTouch`
  kullanır; bu davranış `firstDownAfterTouchingMoreStaysInTheCatalogueRows` ile korunur.
- Telefon/tablet: alt navigasyon beş hedef (Ana Sayfa, Keşfet, Listem, Kaynaklar, Ara) + başlıkta dişli.
- Yerleşim varyantları: `layout`, `layout-w600dp`, `layout-television`, `layout-w600dp-television`;
  aynı binding kimlikleri korunur. Sütun sayısı 2/4/5 (TV). Kaynaklar taban telefon düzeni +
  `layout-w600dp` tablet/TV düzeni ve `item_source_registry.xml` (+`layout-w600dp` varyantı) kullanır;
  yalnız ölçüler `values-television` (kısa TV) ve `values-h720dp-television` (1080p) ile değişir.
- **Listem gömülü panel:** `catalogNavMyList` ve ana sayfadaki "Tümünü gör" ayrı ekran açmaz;
  `CatalogHomeActivity` ray görünürken dört sütunlu `catalogMyListGrid` panelini `loadHomeFavorites`
  ve `ArchiveMyListAdapter` ile doldurur (TMDB-önce kapak, 196 dp 2:3 poster). Back paneli kapatır,
  Ana Sayfa'yı yeniden çizer ve `myListOpen` menü vurgusunu sıfırlar. `ArchiveMyListActivity` sınıfı
  kod tabanında durur ancak güncel gezinme onu çağırmaz.
- Ekranlar: `CatalogHomeActivity` (raflar + bölümler + gömülü Listem), `SourceSearchActivity`,
  `ArchiveCatalogActivity`, `ArchiveDetailsActivity`, `ArchiveMyListActivity` (eski, güncel akışta
  kullanılmıyor), `SourceManagementActivity`, `SourceResultsActivity`, `MainActivity` (URL girişi),
  `SettingsActivity` (Hakkında + kaynak kredileri), oynatıcılar.
- Detay → Ana Sayfa dönüşü tek seferlik `CLEAR_TOP|SINGLE_TOP` niyetiyle yapılır (yığın çoğalması yok).
- Manifest: tüm ekranlar `exported=false`; yalnız başlatıcı niyetleri dışa açıktır.

## 11. Mimari kısıtlar (ihlal edilmemesi gerekenler)

1. Doğrulanmamış içerik "oynatılabilir" olarak sunulmaz; uydurma metadata/görsel üretilmez.
2. Kaynak kimliği, başlık ve oynatılabilirlik kaynak verisinden gelir; TMDB yalnız zenginleştirir.
3. Ekranlar arası niyetler yalnız sabit kimlik taşır; URL/başlık/anahtar paketlenmez.
4. Yeni izin, şema göçü, modül veya dependency yükseltmesi kullanıcı istemeden yapılmaz.
5. Kimlik bilgileri loglanmaz, kopyalanmaz, commit edilmez.

## 12. Geliştirme ortamı ve komutlar

- JDK: `C:/Program Files/Microsoft/jdk-17.0.9.8-hotspot`; SDK: `%LOCALAPPDATA%/Android/Sdk`;
  `local.properties` içindeki `sdk.dir` korunur.
- Ortak Gradle seçenekleri: `--offline --no-daemon --max-workers=2 --console=plain` ve
  `GRADLE_OPTS=-Xmx2048m`; yalnız etkilenen testler çalıştırılır.
- Birim testleri Robolectric (4.12.2) tabanlıdır; `unitTests.isIncludeAndroidResources = true`.
  Ağ, oynatma ve cihaz davranışı bu testlerle kanıtlanmaz.
- Örnek: `.\gradlew.bat :app:testDebugUnitTest --tests "<Sınıf>"`.

## 13. İlgili belgeler

- `docs/FilmHub_V3_Urun_ve_Teknik_Tasarim.md` (v0.2) — ürün/teknik hedef tasarımı.
- `docs/CURRENT_STATE.md` — güncel kısıtlar, checkpoint, bekleyen işler.
- `docs/VALIDATION_BACKLOG.md` — açık doğrulama kalemleri ve durum kodları.
- `docs/archive/INDEX.md` — tarihsel kayıt dizini;
  `docs/archive/PROJECT_STRUCTURE-through-2026-11-06.md` bu belgenin tam sürümünü (tarihsel anlatı
  dahil) saklar.
