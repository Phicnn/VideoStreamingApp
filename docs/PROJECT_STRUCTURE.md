# Proje yapısı ve mimari başvuru

Bu belge **mimari başvuru**dur: yapı, katmanlar ve sözleşmeler. Tarihsel gelişim kayıtları,
tamamlanmış uygulama raporları ve eski kabul notları `docs/archive/` altındadır ve burada tekrar
edilmez. Görev için yalnız ilgili bölümü okuyun.

- Güncel kısıtlar ve doğrulama durumu: `docs/CURRENT_STATE.md`
- Açık doğrulama kalemleri: `docs/VALIDATION_BACKLOG.md`
- Tarihsel kayıt dizini: `docs/archive/INDEX.md`

## 1. Uygulama ve modül yapısı

Tek Gradle modülü: `:app`. Görünen ürün adı **BESWatch**; Gradle `namespace` ve Kotlin kaynak paketi
`com.beswatch.app`, ancak kurulu kimlik ve veri alanını korumak için `applicationId` bilinçli olarak
`com.yourname.app` kalmıştır. Etiket `BESWatch`, launcher adaptive icon + 16:9 TV banner kullanır.
Ayrı modül, Compose, Hilt veya çoklu flavor yok. View Binding + XML kullanılır; Kotlin 1.9.22,
AGP 8.2.2, Gradle wrapper 8.2.1, `compileSdk/targetSdk = 34`, `minSdk = 24`, Java/Kotlin hedefi 1.8.

Paketler (`app/src/main/java/com/beswatch/app/`):

| Paket | Sorumluluk |
| --- | --- |
| `data/catalog` | Kaynak modeli/servisi, kayıt defteri, içerik kimliği, ana sayfa rafları |
| `data/playability` | Oynatılabilirlik doğrulaması, kanıt deposu, TTL, koordinatör |
| `data/archive` | Archive kataloğu, detay/progress/snapshot depoları, M3U, Tilvids, görsel yükleyici |
| `data/stremio` | Add-on mağazası, yetkili manifest/katalog/meta/altyazı istemcisi ve playback sağlayıcısı |
| `data/tmdb` | İsteğe bağlı TMDB zenginleştirme istemcisi ve deposu |
| `data/library` | Archive + TMDb film/dizi favorilerinin tek Listem sıralaması |
| `data/model` | Mevcut medya/sezon/bölüm modelleri |
| `database` | Room veritabanı ve izleme geçmişi |
| `player` | Media3 sarmalayıcı ve parça (ses/altyazı) denetimleri |
| `scraper` | Jsoup/WebView tabanlı içerik çözümleyici ve akış çözücü |
| `ui` | Kök ekranlar, kaynak yönetimi/sonuçları, oynatıcı, ayarlar, ortak adaptörler |
| `ui/catalog` | Ana sayfa, bölümler, kaynak rafları, arama, doğrulanmış katalog |
| `ui/archive` | Arşiv kataloğu, detay, listem, oynatıcı, kart görselleri, niyet sabitleri |
| `ui/stremio` | Add-on yönetimi ve gerçek Stremio Anime katalog/meta ekranları |

### 1.1 BESWatch marka ve launcher yüzeyi

- Manifest `android:label="@string/app_name"` → `BESWatch`; adaptive icon `mipmap-anydpi-v26/
  ic_launcher.xml` + `ic_launcher_round.xml`, legacy yoğunluk PNG'leri ve monochrome B/Play maskesi.
- TV `android:banner` → `drawable-nodpi/catalog_tv_banner.png` (640×360, 16:9, BESWatch wordmark).
- Marka varlıkları `tools/generate_beswatch_assets.py` ile yalnız kullanıcı logosundan üretilir;
  foreground saydamdır, açık dış arka plan taşımaz. Kaynak: `docs/evidence/beswatch-logo-source.png`.
- Ana sayfa ve Kaynak Yönetimi görünür markası `BESWatch`; TV'de tek marka kuralı vardır: Home'da
  ray kapalıyken içerik başlığı, ray açıkken tam ray wordmark'ı; Home dışında ikon rayında iki satırlı
  `BES / Watch` sıkışık markası. Telefonda içerik başlığı korunur.
- Eski `applicationId`, `filmhub-*` M3U protokol anahtarları ve `filmhub_tv_brand` gibi iç kaynak
  adları geriye dönük uyumluluk için korunur; görünen marka değildir.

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
- `UnifiedSourcesActivity`: production-facing Kaynaklar ekranının tek sahibi. Tek
  `activity_unified_sources.xml` telefon/tablet/TV responsive düzenini kullanır; başlık, Geri,
  `+ Kaynak Ekle`, `Tümü / Filmler / Diziler / Videolar / Etkin / Devre Dışı` filtreleri ve kompakt
  kaynak kartlarını taşır. Kartlar `item_source_registry.xml` (+`layout-w600dp` etiketli varyantı)
  ile çizilir; `SourceCardText` tür/rozet/host/durum metnini üretir.
  `unifiedBack` ↔ `unifiedStremio` ↔ `unifiedAdd` D-pad sırası `nextFocusLeft/Right` hedeflerine bağlıdır;
  buton/form stilleri ve dokunmatik akış değişmez.
- Ekle/düzenle formu `dialog_unified_source_edit.xml`, işlem menüsü `dialog_source_menu.xml`, detay
  paneli `dialog_source_details.xml` kullanır. Form ad, URL ve `ContentCategory`
  (Film/Dizi/Video) alır; teknik tür `TechnicalSourceDetector` ile otomatik belirlenir. Otomatik
  kayıt yoktur; ekleme, düzenleme, bağlantı kontrolü, yeniden analiz, etkinleştirme/pasifleştirme ve
  silme onayı butonlarla yürür.
- `SourceRegistryStore` M3U/Archive, `SiteSourceStore` WEB kayıtlarını ayrı tutar;
  `UnifiedSourcesActivity` bunları tek sunumda birleştirir, tek veritabanına dönüştürmez. M3U/HLS
  için `SourceResultsActivity`, Archive için `ArchiveCatalogActivity` açılır. Ekran durumu geri
  dönüşte filtre, kaydırma ve odak bilgisini korur; D-pad ve Back aktif kart/dialog bağlamına göre
  çalışır. Ölçüler `values/source_management_dimens.xml`, `values-television` (kısa TV) ve
  `values-h720dp-television` (1080p) ile ölçeklenir.
- BUL-01 ile eski `SourceManagementActivity`, `SourceRegistryAdapter` sınıfı,
  `activity_source_management.xml` varyantları ve `dialog_source_add.xml` kaldırıldı; canlı
  `SourceCardText` ayrı `ui/SourceCardText.kt` dosyasına taşındı.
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
  Home TMDB rafları bağımsızdır: Popüler Filmler, Trend/Keşfet ve **Popüler Diziler**. Dizi rafı
  `TmdbTvRepository.popular(1)`, gerçek TMDb CDN posterleri, kendi loading/error/Retry durumu,
  `TmdbSeriesDetailsActivity` kart yolu ve kabuk içi `TMDB_SERIES` "Tümünü gör" yolunu kullanır
  (`TmdbSeriesListActivity` üretim gezinmesinden erişilemez — kaldırma kararı bekliyor).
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
- `CatalogSection`: ortak kabuk bölümleri. Filmler = MOVIE, Keşfet = tümü, **Diziler =
  `TMDB_SERIES`** (TMDb popüler grid'i); `SERIES` yalnız kaynak kataloğu tür filtresi olarak kalır.
  Diziler artık ayrı Activity başlatmaz; sol TV rayı/telefon alt navigasyonu aynı kabukta kalır.
  TMDb kapalıyken Diziler hedefi kaynak `SERIES` yoluna düşer; kaynak dizi erişimi Keşfet tür
  filtresinden sürer.
- BUL-03 ile eski `activity_catalog_details.xml` varyantları, `item_catalog.xml`,
  `catalog_series_art.xml`, üç eski detay stringi, `catalog_detail_art_*` dimens girdileri ve
  `CatalogNavigationItem.Television` alt stili kaldırıldı. `CatalogHomeActivity`, poster/grid yolları
  ve `CatalogNavigationItem` üst stili aktiftir; kaynakları topluca silmeyin.
- BUL-05 ile `UnifiedSourcesActivity` liste üretiminde legacy `SourceRegistryStore` WEB satırları,
  eşdeğer bir `SiteSourceStore` kartı varsa yalnız görüntüleme için gizlenir. İki store ayrı kalır;
  eşleşme HTTPS + allowed host + varsayılan port + tam normalize path ve query/fragment yokluğuyla
  muhafazakâr yapılır. Site kartı ad/kategori/enabled/detay/eylemlerde canonical'dır; farklı path,
  query, host veya site kimlikleri ayrı kalır. Filtre/sayaçlar tekilleştirme sonrası hesaplanır.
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
- `PolicyDataSourceFactory` / `PolicyDataSource`: resolved native HTTP üzerinde mevcut Media3
  transport'udur. Her redirect HTTPS/allowlist/private-IP politikasını yeniden doğrular; manuel
  redirect sayısı en fazla üçtür. İlk ve same-host yetkili header'ları korunur; cross-host hop'ta
  `Authorization`/`Cookie`/`Proxy-Authorization` isimleri harf bağımsız kaldırılır. Hassas olmayan
  çözülmüş provider header'ları korunur. İzin verilen host kümesi ve üst akış header sınırları daraltılmaz.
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

## 7. TMDB zenginleştirme ve dizi UI (isteğe bağlı)

- `TmdbClient`/`TmdbRepository`/`TmdbMovie`: Bearer read-token tercih, API anahtarı alternatif;
  yapılandırma yoksa tamamen etkisiz.
- **Stage 7B dizi katmanı:** `TmdbTvRepository` ayrı TV uçları, 64 girişli LRU/TTL önbelleği ve
  tek-uçuş istekleri kullanır. Dizi detayı `credits` (sınırlı güncel kadro) kullanır; büyük
  `aggregate_credits` yanıtı 1 MB sınırını aştığı için istenmez.
- `TmdbSeriesListActivity` Popüler/Trend/Katalog listelerini, `TmdbSeriesDetailsActivity` sinematik
  detayı, gerçek sezonları (Specials dahil), tembel sezon/bölüm yüklemesini ve favoriyi sunar.
  Home'daki Diziler "Tümünü gör" bu listeyi açar; Ana Diziler hedefi ise ortak kabuktaki
  `TMDB_SERIES` grid'idir.
  UI 08 B+ ortak hero ve bölüm kartlarını kullanır. Geniş görünümde sezonlar bölüm listesinin yanında,
  dar görünümde yatay şerittedir. Activity sezonu, bölüm odağını ve kaydırmayı yeniden oluşturulurken geri yükler.
  İlk bölüm seçimi kaynak arar. Geçerli Diziyou sayfası veya yetkili aday/resolver Oynat eylemini açar.
  Keşif sonucu ile oynatma onayı ayrı durumlardır.
- BUL-02 ile eski `EpisodeBottomSheet`, `EpisodeAdapter`, `layout_episode_bottom_sheet.xml` ve
  `item_episode.xml` kaldırıldı; aktif sezon/bölüm seçimi `TmdbSeriesDetailsActivity` +
  `ItemTmdbEpisodeBinding` üzerinden yürür. `EpisodeNavigation`, `EpisodeTitleFormatter` ve
  `data/model/MediaModels.kt` (`Series`/`Season`/`Episode`) canlıdır; `Series` özellikle
  `ExoPlayerManager` tarafından kullanılır ve kaldırılmamalıdır.
- **Stage 7C:** `PlaybackSubject` film ile `SeriesEpisode` kimliğini ayırır; `DiscoveryRequest`
  episode alanlarını ve `DiscoveryHit` açık `SERIES_EPISODE` + doğrulanmış sezon/bölüm taşır.
  `WebDiscoveryCoordinator` başlık benzerliğiyle bölüm `FOUND` üretmez; film/bölüm çapraz eşleşmez.
  Yetkili provider → resolver → mevcut `ArchivePlayerActivity` Media3 yolu korunur. Bölüm ilerlemesi
  yalnız `PLAYBACK_CONFIRMED` sonrası `TmdbLibraryStore.saveEpisodeProgress` ile yazılır; debug test
  harness'i izole `EpisodeProgressSink` kullanır ve kullanıcı DB'sine yazmaz.
- **Stage 5B.2 prototype (debug-only):** `PrototypeMovieDetailsActivity` gerçek TMDb detayını,
  read-only `FullHdFilmDiscoveryAdapter` autocomplete eşleştirmesini, fixture adayını, kontrollü
  HLS resolver'ını ve Media3 onayını birleştirir. Canlı site Cloudflare 403 dönerse adapter bunu
  bypass etmeden hata olarak raporlar; production adapter/provider kaydı boş kalır.
  `PlaybackHostRegistry`, resolver'ın candidate + resolved host kümesini exact-host grant'larıyla
  sınırlar; resolver yeni CDN host'u otomatik yetkilendiremez. Debug `PrototypePlaybackResolver`
  yalnız `test-streams.mux.dev` için grant alır; normal `TmdbMovieDetailsActivity` hâlâ boş adapter ve
  null provider kullanır.
- **Stage 5B.3 prototype (debug-only):** `WebViewPrototypeActivity` gerçek film sayfasını görünür
  standart WebView'de açar; JavaScript/DOM storage açıktır, medya kullanıcı jesti ister. URL intent
  ekstraından gelir; top-level navigasyon yalnız HTTPS ve doğrulanmış film/player host'larıyla
  sınırlıdır. `WebChromeClient` tam ekran video ve izin reddi sağlar; `addJavascriptInterface`,
  dosya/Content erişimi, popup veya medya URL yakalama yoktur. `Teşhis` yalnız sayfa/iframe
  origin'lerini ve video elemanı durumunu okur. Gerçek sayfada oynatıcı `rapidvid.org` cross-origin
  iframe'inde çalışır; WebView kendi Chromium medya hattını kullanır ve Media3'e bağlanmaz.
- **Stage 5B.4 prototype (debug-only):** `TmdbMovieDetailsActivity` içine iki protected hook eklendi:
  `directWebPlaybackUrl(movieId)` ve `openDirectWebPlayback(url)`. Main kaynak varsayılanı
  `web_prototype_movie_id=0` / boş URL olduğu için production Oynat kapalıdır. Debug resource overlay
  yalnız TMDb **157336**'yı doğrulanmış sayfaya eşler; normal TMDb detayı bu config'i okuyup
  package-scoped `WEB_PROTOTYPE` intent'i ile mevcut `WebViewPrototypeActivity`'yi açar. Diğer TMDb
  kimlikleri normal keşif/provider yolunda kalır ve Oynat kapalıdır. WebView `onPause`/`onDestroy`
  ile medyayı durdurur; Back WebView'ü kapatıp aynı TMDb detayına döner. Gerçek film Media3'e
  bağlanmaz; production Play hâlâ kapalıdır.
- **Stage 5B.4.1 player-only (debug-only):** `WebViewPrototypeActivity` varsayılan modda film
  sayfasını **görünmez** yükler, yalnız parent DOM'daki sağlayıcı iframe `src`/`data-src` değerini
  okur ve sağlayıcı embed'ini doğrudan tam ekran WebView'de açar. URL çubuğu, debug butonları,
  durum satırı ve site header/menü/arama kutusu yoktur; teşhis yalnız `webview.debugTools=true`
  ekstraıyla açılır. Sistem çubukları gizlenir; `onShowCustomView`/`onHideCustomView` uygulanır
  ancak sağlayıcı bu emülatörde ayrı native custom-view olayı üretmedi. Back
  `dispatchKeyEvent` ile yakalanıp Activity'yi kapatır; ses odağı bırakılır. Embed URL dinamik
  parent iframe'den gelir, cross-origin iframe dokümanı okunmaz ve medya URL'si çıkarılmaz.
- **Stage 5B.4.2 Media3 HLS probe (debug-only):** `HlsMedia3ProbeActivity` düz `ExoPlayer` +
  `DefaultMediaSourceFactory` + `DefaultDataSource` kullanır; production pipeline'a bağlı değildir.
  `HlsManifestProbe` master/medya playlist alanlarını ayrıştırır (STREAM-INF, MEDIA:AUDIO,
  EXT-X-MAP, CODECS, RESOLUTION, KEY). Yerel ffmpeg ile üretilen AV1/AVC fMP4 `.jpg` fixture'ları
  yalnız test HTTP sunucusundan servis edilir; kaynak ağacına gerçek/protected URL eklenmez.
  TV'de AV1 track'i algılandı ancak cihazda `video/av01` decoder'ı yoktu; H.264 kontrolü ve
  audio-only HLS Media3 ile oynadı. Bu sonuç gerçek film başarısı değildir.
- **Stage 5B.4.3 decoder değerlendirmesi:** Aynı debug probe artık decoder adı, render edilen kare,
  dropped frame, buffering ve audio underrun metriklerini loglar. TV'de AV1 yoksa kullanıcıya açık
  hata verir. Pixel API35'te platform `c2.android.av1-dav1d.decoder` ile AV1 track açıldı; ancak
  1080p yazılım decode ~6.4 fps, 50 dropped frame ve audio underrun üretti. Official
  `Libdav1dVideoRenderer`/`media3-decoder-av1` Maven'de yayınlanmıyor; kaynak+NDK r27+Meson/Ninja/
  nasm/CMake ile Linux/macOS derlemesi gerektiriyor. Bu nedenle extension entegre edilmedi ve
  Media3 1.2.1→1.9.0 toplu yükseltmesi yapılmadı.
- **Stage 5B.5 genel film→WEB eşleştirmesi (debug):** `WebPageCatalog`, aynı indeksli
  `web_page_tmdb_ids/titles/years/urls` kaynaklarını `VerifiedWebPage` listesine dönüştürür; main
  kaynaklar boş, debug overlay yalnız incelenmiş girdiyi taşır. Eşleşme tam TMDb id + yıl + normalize
  başlık/orijinal başlık + HTTPS `.now` `/film/` URL'sini birlikte ister; yalnız başlık eşleşmesi kabul
  edilmez. `TmdbMovieDetailsActivity` Oynat'ı yalnız bu eşleşmede açar ve WebView'a TMDb id + URL
  gönderir. `WebViewPrototypeActivity` `exported=false` olup gelen id'yi katalogdan yeniden çözer ve
  URL birebir eşleşmezse reddeder; keyfi URL/popup/dış hostlar güvenilmez. Yeni Room tablosu yoktur;
  production katalog boş kaldığından production Play kapalıdır.
- **Stage 5B.5.1 dinamik çoklu sağlayıcı (debug):** `FilmSourceStore`, `film_source_registry`
  SharedPreferences dokümanında film başına birden fazla `FilmSource` tutar; kimlik
  `tmdbId:providerId`'dir ve URL/başlık kimlik değildir. `WebProviderProfile` FullHD ve FilmDozu
  için sayfa/oynatıcı hostlarını ayrı allowlist olarak tanımlar; yeni host otomatik güvenilmez.
  `FilmSourcesActivity` ekleme, URL'yi sayfa metadata'sıyla doğrulama, düzenleme, silme ve ayrı
  `FILM_MATCH_VERIFIED`, `PLAYBACK_USER_CONFIRMED`, `PLAYBACK_TECHNICALLY_CONFIRMED` durumlarını
  yönetir; eski `playbackVerified` kaydı yalnız kullanıcı onayına taşınır, teknik gözlem iddia
  edilmez. Player ve yönetici Activity'leri `exported=false`. `TmdbMovieDetailsActivity` debug'da
  dinamik kaynakları yükler, birden fazla kaynakta seçim ekranı açar ve yalnız film eşleşmesi +
  kullanıcı onayı olan kaynağı başlatır. FullHD RapidVid oynatması korunur. FilmDozu Vidmoly
  embed'i HLS/MPEG-TS (`androidhls`) kullanır; TV WebView 139'un native HLS hattı olmadığından
  “Unable to play media” verir. Room migration/table eklenmemiştir; production kaynak UI/Play kapalıdır.
- **Stage 5B.5.3 SITE_SOURCE keşfi ve ortak oynatma stratejileri (debug):** `SiteSourceStore`
  (`site_source_registry`) yalnız site ana URL'sini ve profil yeteneklerini saklar; bilinmeyen host
  `UNSUPPORTED` olur ve otomatik güvenilmez. `FilmDiscoveryService`, mevcut
  `WebDiscoveryCoordinator` sınırlarıyla (10 kaynak/4 eşzamanlı/host kilidi/15 sn)
  `FullHdDiscoveryAdapter` (sağlayıcı autocomplete `dizilink`) ve `FilmDozuDiscoveryAdapter`
  (`/ara?q=` kartları) üzerinden film sayfasını bulur; slug tahmin edilmez. Bulunan sayfa
  `FILM_MATCH_VERIFIED` olarak `origin=DISCOVERED` kaydedilir; aynı provider için manuel kayıt
  sessizce ezilmez. `PlaybackStrategies` WEBVIEW_EMBED/WEBVIEW_HTML5/MEDIA3_HLS/MEDIA3_MP4/
  UNSUPPORTED seçeneklerini tanımlar; doğrudan yetkili medya URL'si olmadan Media3 seçilmez.
  `SiteSourcesActivity` debug-only'dir; film detayındaki `Kaynaklarda Ara` production'da görünür,
  ancak gerçek WebView oynatma debug harness'ındadır ve production Play kapalıdır.
- **Stage 5B.6 tek Kaynaklar, içerik kategorileri ve teknik tür algılama:** `UnifiedSourcesActivity`
  `SourceRegistryStore` (M3U/Archive) ile `SiteSourceStore` (WEB) kayıtlarını tek TV/telefon
  ekranında gösterir; kullanıcı yalnız ad, URL ve `ContentCategory` (MOVIE/TV_SERIES/VIDEO)
  seçer. `TechnicalSourceDetector` bilinen profil, archive canonical, uzantı ve gerektiğinde
  M3U/HTML içerik sniff'i ile iç teknik türü belirler; doğrulayamazsa UNKNOWN döner. WEB kayıtları
  SiteSourceStore'a, M3U/HLS/Archive legacy store'a `UNANALYZED` olarak yazılır; bilinmeyen legacy
  kategoriler boş bırakılıp inceleme olarak gösterilir. `SiteSourceEligibility` keşiften önce
  kategori filtresi uygular; 10/4/host/15 sn sınırları korunur. BUL-01 ile eski
  `SourceManagementActivity` kaldırıldı; `UnifiedSourcesActivity` tek aktif kaynak yönetimi ekranıdır.
- **Stage 5B.6.1 Kaynaklar tamamlama:** `UnifiedSourcesActivity` M3U/HLS için
  `SourceResultsActivity`, Archive için `ArchiveCatalogActivity` açar; M3U/Archive satırlarında
  `SourceAnalyzer` ile gerçek katalog sayımı yapan **Analiz Et** bulunur ve sonuç yalnız ilgili
  `SourceRegistryStore` satırına `analyzed()` ile yazılır. Analiz edilmemiş satırlar `count=null`
  gösterir. `TechnicalSourceDetector` HLS gövdesini `#EXT-X-*` ile M3U listesinden ayırır; bilinmeyen
  biçim UNKNOWN kalır. `displayName`/`siteName` alanlarında literal `"null"` reddedilir ve güvenli
  fallback kullanılır. Ekran diyalogları koyu BESWatch temasında, aksiyon/filtre satırları yatay
  kaydırmalı ve D-pad odak çerçevelidir.
- **Stages 5B.7/5B.8 oynatıcı ve ilerleme:** `ArchivePlayerActivity` Media3 yüzeyinde merkez
  Play/Pause, yüzeyde sol/sağ ±10 sn seek, aşağı ile kontrol odağı ve Back ile önce track/control
  kapatma uygular. `TmdbLibraryStore` mevcut Room v1 `watch_history` satırında film ilerlemesini
  (`tmdb:movie:<id>`) ve bölüm ilerlemesini (`tmdb:tv:<id>:sXXeYY`) ayrı tutar;
  `TmdbMovieProgressSink`/`EpisodeProgressSink` oynatıcı sınırıdır. WebView debug oynatıcısı,
  provider sayfasındaki gerçek `video` elemanından yalnız konum/süre okuyup resume/restart ve
  ±10 sn seek uygular; iframe DOM'u, token/cookie çıkarımı yoktur. `EpisodeNavigation` gerçek
  sezon/bölüm numaralarıyla önceki/sonraki gezinmeyi deterministik hesaplar. Home continue rafı
  Archive/M3U yanında doğrulanmış TMDb film/bölüm ilerlemesini gösterir.
- **Stage 5B.8.1 dizi devam/geçiş:** `SeriesResumeStore` son açılan sezon/bölüm kimliğini
  SharedPreferences'te tutar; doğrulanmış konum yalnız Room v1 `tmdb:tv:<id>:sXXeYY` satırından
  okunur. `TmdbSeriesDetailsActivity` resume kartında Continue/Restart/Episodes sunar ve ancak
  eşleşen bölüm adayı bulunursa oynatır. `ArchivePlayerActivity` çözümlenmiş
  `PlaybackSubject.SeriesEpisode` oturumunda Önceki/Sonraki/Bölüm Listesi/Baştan satırı ekler;
  seçim sonucu dizi detayına döner, aynı sezon veya sonraki gerçek sezonun ilk bölümü seçilir.
  Son bölümde uydurma bölüm üretilmez; gerçek WEB dizi sağlayıcısı olmadığından bu akış
  kontrollü Media3 ve UI testleriyle sınırlıdır.
- **Stage 5B.9 üretim Web oynatıcı/Diziyou:** `ui.web.WebPlaybackActivity` yalnız
  `FilmSourceStore` içindeki doğrulanmış, kullanıcı onaylı kaynak veya review edilmiş legacy
  sayfa kataloğuyla açılır; `exported=false`, sayfa/URL/host sağlayıcı profiline karşı yeniden
  doğrulanır. Sağlayıcı iframe'inin yalnız genel `src`/`data-src` değeri okunur. Film ilerlemesi
  aynı `TmdbLibraryStore` yoluyla yazılır. Sezon/bölüm Web sayfası için bellek-içi
  `WebPlaybackPageStore` tokenı kullanılır; dış Intent'ten keyfi URL kabul edilmez.
  `DiziyouDiscoveryAdapter` site aramasında başlık + sezon/bölüm numarasını birlikte doğrular;
  Diziyou aynı hosttaki `/player/<id>.html` iframe'i `playerPathPrefix` ile ayrılır. Debug
  probe/controlled harness sınıfları yalnız debug source set'inde kalır.
- **Stage 5B.10.1 görünür altyazı ve Home dizi devamı:** `WebPlaybackActivity`
  sağlayıcı sayfasından doğrulanmış `storage.diziyou.one/subtitles/...vtt` adreslerini okur,
  `WebVttParser` ile cue'lara ayırır ve native bir `TextView` katmanında gösterir. Native
  `Altyazı` düğmesi `Türkçe → English → Kapalı` döngüsü yapar; video.js track'leri seçim
  sırasında kapatılır, böylece çift altyazı oluşmaz. Sadece `track.mode=showing` yeterli
  sayılmaz. `SeriesContinuePicker` Home'da her dizi için son açılan bölümü (yoksa en yüksek
  sezon/bölüm) seçer; Home kartı hedef sezon/bölüm/konumu dizi detayına taşır ve detay hedefi
  otomatik açar. Kart genişliği üçlü raya göre hesaplanır. Debug kontrollü VTT activity'si
  yalnız debug source set'indedir.
- `CatalogHomeActivity` ortak menü hedeflerini ana sayfadaki Tümünü Gör bağlantılarında da kullanır.
  Keşfet, Filmler ve Diziler sunucu tarafı tür sorgularını ve bağımsız film/dizi sayfalarını kullanır.
  `TmdbBrowseGenres` tür eşlemelerini sağlar. `tmdbPosterColumns` kullanılabilir genişlikten sütun sayısını hesaplar.
- `TmdbSearchActivity` varsayılan Tümü kapsamıyla açılır. Filmler ve Diziler bağımsız istek ve
  sayfalama kullanır, sonuçlar ortak poster grid'inde gösterilir.
- `AboutActivity` Ayarlar üzerinden uygulama sürümünü ve TMDb atfını gösterir.
- `UnifiedSourcesActivity` aynı kaynak depolarından tek liste oluşturur. Geniş ekran sağ detay
  paneli, dar ekran modal kullanır. Ekleme/düzenleme formu dönüşte taslağı geri yükler.
- Ana Diziler girişi ortak kabuk `CatalogSection.TMDB_SERIES` grid'idir; TMDb kapalıyken kaynak
  `CatalogSection.SERIES` yolu korunur. Kaynak dizi yönetimi Kaynaklar/Keşfet üzerinden erişilebilir.
- **Listem tek sıralama:** `LibraryList.merge(archive, movieFavorites, seriesFavorites)` yalnız
  favorileri alır; başlık (küçük harf) + kimlik ile deterministik sıralar. Home önizlemesi bu listenin
  ilk 10 kaydıdır; gömülü panel ve `ArchiveMyListActivity` aynı fonksiyonu kullanır. `archive:*`,
  `tmdb:movie:<id>` ve `tmdb:tv:<id>` kayıtları birleşir; bölüm ilerleme satırları favori kartına
  dönüşmez. Dizi favorisi `seasonIndex=-1`, `episodeIndex=-1` sentinelidir.
- Archive detay eşleşmesi **normalize başlık + bilinen yıl** ile benzersiz olmalıdır; sonuç detay
  kimliği/başlık/yıl ile yeniden doğrulanır. `PosterEnricher`, katalog/Listem kapakları ve bölüm türleri
  için de film araması kullanır; yıl yoksa tek kesin başlık eşleşmesini kabul eder, yoksa kaynak görseli kalır.
  İlk zenginleştirme grubu 8 öğedir; bölüm türleri arka planda tamamlanır. Odaklanan afiş arka planı renklendirir.
- `PosterEnricher` örneği eşleşmeleri/sonuçsuz aramaları bellekte tutar. Kalıcı TMDB önbelleği ve
  kimlik göçü yoktur. Kaynak kimliği/oynatılabilirlik her zaman otoritedir.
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
  Ayarlar dişlisi. TV rayı dinamiktir: içerikte 64dp ikon şeridi, içerik sınırında SOL ile 176dp marka/
  etiketler; YUKARI/AŞAĞI içerikten rayı açmaz. İlk odak görünür içerikte kurulur. **Diziler** aynı
  kabukta `TMDB_SERIES` bölümüdür; Filmler/Diziler/Keşfet geçişleri rayı ve geri dönüş odağını korur.
  Ana sayfa içerik odaklıdır (İzlemeye devam et · Popüler Filmler · Popüler Diziler · Keşfet · Listem
  satırı); kaynak başına raflar ve kaynak kartı ana sayfadan kaldırılmıştır. Dokunmayla odaklanan bir satır eylemi
  (ör. katalog More oku) için AŞAĞI, `handleHomeDpad` içinde sahiplenilir: bir sonraki satırın ilk
  kartına iner; navigasyon rayına sarmaz. `focusFirstCard` touch modunda `requestFocusFromTouch`
  kullanır; bu davranış `firstDownAfterTouchingMoreStaysInTheCatalogueRows` ile korunur.
- Telefon/tablet: alt navigasyon beş hedef (Ana Sayfa, Keşfet, Listem, Kaynaklar, Ara) + başlıkta dişli;
  Başlık `catalogSeriesShortcut` kısayolu kaldırıldı (2026-11-25); telefonda `TMDB_SERIES` bölümüne giriş
  Home Popüler Diziler "Tümünü gör" üzerinden, TV'de ray düğmesiyle.
- Yerleşim varyantları: `layout`, `layout-w600dp`, `layout-television`, `layout-w600dp-television`;
  aynı binding kimlikleri korunur. Sütun sayısı 2/4/5 (TV). Kaynaklar responsive
  `activity_unified_sources.xml` ve `item_source_registry.xml` (+`layout-w600dp` varyantı) kullanır;
  yalnız ölçüler `values-television` (kısa TV) ve `values-h720dp-television` (1080p) ile değişir.
- **Listem gömülü panel:** `catalogNavMyList` ve ana sayfadaki "Tümünü gör" ayrı ekran açmaz;
  `CatalogHomeActivity` ray görünürken dört sütunlu `catalogMyListGrid` panelini `LibraryList.merge`
  ve `ArchiveMyListAdapter` ile doldurur (TMDB-önce kapak, 196 dp 2:3 poster). Back paneli kapatır,
  Ana Sayfa'yı yeniden çizer ve `myListOpen` menü vurgusunu sıfırlar. `ArchiveMyListActivity` aynı
  merge'i tam ekran Listem için kullanır; güncel gezinme onu çağırmaz.
- Ekranlar: `CatalogHomeActivity` (raflar + bölümler + gömülü Listem), `SourceSearchActivity`,
  `ArchiveCatalogActivity`, `ArchiveDetailsActivity`, `ArchiveMyListActivity` (ortak merge'li tam ekran
  Listem; gezinme çağırmıyor), `UnifiedSourcesActivity`, `SourceResultsActivity`, `MainActivity` (URL girişi),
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

## 13. Native-first playback and diagnostic Direct URL player

**Product decision (2026-12-03):** BESWatch is not a browser. The normal flow is Home → TMDb/source
detail → season/episode (when applicable) → existing native `VideoPlayerActivity`/`ArchivePlayerActivity`
with Media3. Website home/menu/series/episode browsing, virtual cursor and TV web keyboard are not
part of normal playback. `DirectWebPlayerActivity` below remains a diagnostic/fallback surface; a
temporary direct-URL handoff is allowed only for explicitly authorized media.

- `MainActivity.submit()`: direct HTTPS `.mp4/.m3u8` goes to existing `VideoPlayerActivity`; other
  HTTPS URLs open `DirectWebPlayerActivity` for manual web browsing and playback.
- `DirectWebPlayerActivity`: HTTPS-only WebView; JS probes normal HTML5, open shadow roots and
  same-origin iframes, and reads only explicitly exposed media metadata. Three TV modes: WEB
  (page navigation/scroll), VIDEO (OK play/pause, left/right seek only if the media element is
  controllable), CURSOR (virtual cursor + OK touch).
- Automatic Media3 handoff occurs only when a direct authorized HTTPS media URL is exposed and no
  session-wide WebView preference exists. `WebView'da izle`/return from Media3 disables automatic
  handoff for the session; manual `Media3'te aç` remains available. The existing Media3 player is
  used; no second player engine.
- Provider fullscreen uses `WebChromeClient` custom-view when offered; app overlay/cursor stay above
  it and Back exits custom-view before page navigation. CSS fullscreen is limited to compatible
  same-origin HTML5. No hidden token/cookie extraction, DRM or access-control bypass.

## 14. Stremio add-on native integration

- `data/stremio/StremioAddonStore` stores user-installed manifest URLs and validated manifest
  fields (`id`, name, version, types, resources, idPrefixes, enabled) in private
  SharedPreferences; HTTPS-only, no auto-install or URL logging. Writes are fail-closed
  (HARDENING-001/BUL-18): a tolerant display `read()` is separated from a strict
  `readForWrite()`; corrupt/unreadable/oversized documents (256 KiB ceiling) reject
  `addOrReplace`/`setEnabled`/`remove` and leave the original bytes untouched, and one
  companion-object lock serializes cross-instance read-modify-write.
- `StremioClient` implements the documented manifest and `/stream/{type}/{id}.json` protocol
  using platform HTTP; only direct HTTPS MP4/HLS `url` streams are accepted. `infoHash`, magnet,
  externalUrl and ytId are ignored. `behaviorHints.proxyHeaders.request` is passed as player
  headers without logging.
- `StremioIdentityMapper` uses existing TMDb `imdbId`; movie `tt…`, series episode `tt…:S:E`.
  Missing IMDb identity returns no candidate; no title-similarity fallback.
- `StremioCandidateProvider` implements the production `PlaybackCandidateProvider`; it creates a
  candidate whose `pageUrl` is the add-on stream endpoint. `StremioPlaybackResolver` (id
  `stremio`) resolves it to `ResolvedPlayback(uri, mimeType, headers, allowedHosts)`, registered
  idempotently by `StremioPlaybackSupport`.
- `TmdbMovieDetailsActivity` Play/Continue/Restart and `TmdbSeriesDetailsActivity` episode Play
  use `PlaybackSessionStore` + `ArchivePlayerActivity.resolvedIntent()`; the existing Media3
  resolved player remains the only playback engine. `StremioAddonsActivity` is opened from the
  existing Sources toolbar for add/edit/enable/disable/remove.
- This flow is native-only: no WebView, cursor, site navigation, torrent/DRM support, or external
  downloader.
- **Resources/capabilities:** manifest `resources` may be strings or `{name,types,idPrefixes}`
  objects; `StremioAddonStore` persists independent `stream`/`catalog`/`meta`/`subtitles`
  capabilities and optional anime type. Add-on manager filters All/Film/Series/Anime/Subtitles;
  add-ons without stream are valid (e.g. subtitles-only).
- **Subtitles:** selected source candidate carries an add-on `/subtitles/{type}/{id}.json`
  endpoint; `StremioClient.fetchSubtitles()` parses HTTPS subtitle links and language metadata.
  `StremioPlaybackResolver` adds bounded, non-fatal `ResolvedSubtitleTrack` entries (Turkish first);
  `ArchivePlayerActivity` builds Media3 `SubtitleConfiguration` entries with correct SRT/VTT/ASS
  MIME and keeps existing embedded/Wyzie subtitle paths untouched. Unknown-format Stremio text
  sources default to SRT (`application/x-subrip`), matching OpenSubtitles responses. Anime types
  are displayed only; no TMDb↔Kitsu/AniList identity inference.
- **Independent subtitles:** `StremioSubtitlesSupport.query` reads enabled subtitle-capable add-ons
  whose type and IMDb (`tt`) prefix match the requested `PlaybackSubject`, with at most four
  concurrent requests, per-provider 7 s and global 15 s deadlines. It never requires a stream or
  calls `StremioPlaybackResolver`. Literal endpoint prefixes such as `kitsu:` are accepted by the
  manifest store but cannot masquerade as IMDb ids; non-IMDb anime sources are not mixed into TMDb
  identity. Turkish (`tr`/`tur`) subtitle results are sorted first.
- **Production subtitle transport:** `StremioPlaybackSupport.initialize` registers the resolver
  with the real application Context. `StremioPlaybackResolver.subtitleTracksFor` validates the
  canonical subtitle endpoint identity (Movie/series + exact season/episode), normalizes the
  **base** IMDb id before `StremioSubtitlesSupport.query`, then deduplicates and returns real
  `ResolvedSubtitleTrack` entries. Season and episode are added once by `PlaybackSubject`.
  Legacy context-less candidates retain their existing endpoint fallback. Provider failures/timeouts
  don't produce subtitles. Blocking socket fetches may still overrun a coroutine's soft deadline.
- **Manifest transport:** manifest reading uses a 15 s read bound for slow cold hosts; stream/subtitle
  URL fetches keep their existing deadlines. Registration and API errors do not replace existing
  registries or treat missing streams as playable media. Catalog/meta bodies use bounded
  timeouts, payload limits and cancellation-driven socket disconnection; no new transport exists.
- **Resource scoping and identities:** `StremioManifest.permits` evaluates the matching
  `StremioResource` object's `types`/`idPrefixes`; absent fields inherit the manifest-wide lists.
  The store retains its original compact add-on fields and fail-closed write guards. No catalog
  capability or returned provider ID rewrites a stored source into a TMDb/Archive/playback subject.
- **Native anime catalog/meta:** `StremioAddonStore.read()` selects only enabled catalog-capable
  providers; `StremioAddonsActivity` supplies the existing-toolbar Anime entry and does not
  auto-configure providers. A provider without advertised catalogs is not queried with guessed IDs,
  and opaque required extras are not supplied by the generic UI.
- `StremioClient.fetchCatalog` accepts only a declared catalog and declared extras. It builds
  `/catalog/{type}/{catalog-id}/EXTRA.json`, with optional search, explicitly allowed genre/options
  and declared skip, as one `&`-joined UTF-8 percent-encoded path segment (`%20`, not path-form `+`).
  `StremioCatalogParser.page` retains actual opaque IDs/types/titles/year/HTTPS posters and raw
  response counts for the next skip; duplicate opaque IDs do not become new cards.
- `AnimeCatalogActivity` uses the existing `GridLayoutManager`, `item_archive_catalog` and
  `ArchiveCardImages`/`ArchiveThumbnailLoader` URL-image path. Catalog/type choice comes from the
  fetched manifest, search is only enabled for declared search extras, and genre choice comes from
  declared options. Retry/More/cancellation/focus restoration share this controller. Return restore uses
  bounded pending focus: actual child attachment honors the still-selected opaque id + view.tag, only while
  attached/shown/not-ending. User focus clears stale pending; `entriesClear`, generation/budget exhaustion
  and destroy also clear it. Existing exact 4-total-page budget and provider/type/name scoping remain.
  `nextSkipAfterResults` stops if no new item is added or if skip is not declared; a short page or
  guessed fixed page size is not regarded as exhaustion.
- `AnimeDetailsActivity` navigates through `animeCatalogUri(base,type,id)` and calls
  `StremioClient.fetchMeta` using the exact ID and returned type of the selected card. Meta id/type
  must match that request. Descriptions, release info, rating, runtime, genres, HTTPS poster/backdrop
  and `videos` season/episode/title/runtime/overview are optional observations, never manufactured.
  IMDb is a separate display identity; it is not converted to a TMDb ID. Missing artwork has the
  existing card fallback, and omitted values do not generate fake season/episode rows.
- This catalog path has no Media3/Archive-player invocation. `ui/stremio/AnimeCatalogActivity.kt`,
  `AnimeDetailsActivity.kt` and their necessary layouts/strings are non-exported activities; the
  existing Sources/add-on navigation, theme, poster component dimensions and main TMDb catalog
  remain distinct. A catalog card is metadata, not automatic playability evidence.
- **Multi-source layer:** `StremioMultiSourceEngine` queries every enabled compatible add-on in
  bounded parallel with per-add-on/global deadlines, isolates failures and deduplicates direct
  stream URLs. `StremioCandidateProvider.candidatesFor()` returns one candidate per source;
  `StremioPlaybackSupport` plays one source directly or opens `StremioSourcePickerDialog` for
  multiple candidates, then reuses `PlaybackSessionStore`/`ArchivePlayerActivity`. A selected
  candidate is resolved without re-fetching its stream; exact movie vs series-episode identity is
  preserved.

## 15. Anime category and shared controller integration (UI-ANIME-001)

- `CatalogSection.ANIME` is a native category, with no synthetic TMDb `ContentKind`. In `CatalogHomeActivity`
  it is an ordinary content surface in the already existing shell; source installation/management remains in
  `UnifiedSourcesActivity` and `StremioAddonsActivity`. Source configuration never makes Anime a sub-page of a
  technical add-on screen. The TV menu entry is after Diziler and before Listem. The existing mobile bottom
  navigation adds Anime to its horizontal scroll container; the other destinations/theme remain untouched and
  phone/tablet physical-device qualification is not claimed.
- `ui/catalog/AnimeHomeSection.kt` is the common native browsing host. It uses shared `catalogGrid`, compact
  `CatalogGenreControls`, the existing `catalogMore` footer, `M3uCatalogAdapter`, `HomePosterCard`/portrait
  measurement and focus-border conventions. There is no technical manifest/search/provider/Apply widget in
  this view. The Home preview has at most ten genuine enabled-provider results and lives after Diziler and
  before Listem; it does not create an empty incompatible-provider shelf. `catalogAnimeAll` opens this exact
  native category in `CatalogHomeActivity`, rather than a technical activity.
- `ui/stremio/AnimeCatalogController.kt` is the one catalog-state path for both `AnimeHomeSection` and the
  retained technical `AnimeCatalogActivity`. It shares `StremioClient`/manifest/parser state, enabled sources
  matching `enabled && hasCatalog && hasAnime`, selected catalog type/id, declared raw genres/search/skip,
  duplicate-stop nextSkip, bounded retries and cancellation. Restoration is capped at **four total requests**,
  with the first request included. Declared metadata is not a new playback entitlement. Declarations
  requiring configuration are not guessed or auto-installed.
- The provider base, catalog id/type and returned item raw type/id are kept as opaque source identities.
  `AnimeDetailsActivity.intent(...)` forwards that exact identity; no title-to-ID inference or TMDb conversion
  is present. Episodes/meta video data remain metadata, not stream permission. `CatalogGenreControls.Choice.id`
  is only a local filter index; catalog extra values continue to use raw declared value semantics. This is
  distinct from the separate, TMDB-first public Search screen and deferred multi-provider Anime search.
- Pure pagination keeps existing `M3uCatalogAdapter` holders through `submit()`; a changed dataset/base or
  filter receives a new bound adapter instead of allowing index aliases. Scrolling near an available new
  row sequentially prefetches using the controller’s declared skip/loading restrictions. Clicking More and
  approaching the edge are separate user routes, not extra unbudgeted restoration work.
- `CatalogSectionState` stores selected raw key, width/column-compatible layout state and focus epoch.
  Pending D-pad focus resolves a real immutable item and then matches exact raw type/id, exact bound
  base/catalog/type and raw genre/search, actual child adapter position, active/not-ending, attachment and
  visibility. Queued focus is canceled on new directions/source-swap/lifecycle change/exhaustion/section
  switch; newer user focus wins. No placeholder child can satisfy a future page identity.
- During in-place append/focus updates, the **live firstVisible child + top** is preserved. Saved section
  `layoutState` is used only when no live attached anchor exists, because forcing an older saved layout
  during focus changes can drop focus and cause navigation fallback. This is the Anime-only focus/viewport
  repair; shared Film/Series measurement, cross-provider catalogs and player behavior were not redesigned.
- Sensitive installation URL/credential fields are not emitted by this architectural path; no SDK, dependency,
  store-format/Room migration, media player or host-policy change is attached to the native category.

## 16. Birleşik kimlik ve dar keşif temeli (UNIFIED-IDENTITY-001)

- `data/stremio/AnimeEpisodeIdentity.kt` bağımsız, değişmez bölüm kimliğidir. Açıkça güvenilen normalize kurulu add-on URL'sini (`providerNamespace`), gerçek metadata türünü (`rawType`), meta kaynağını (`rawMetaId`), seçilen gerçek `StremioMetaVideo.id`yi (`rawVideoId`) ve varsa gerçek sezon/bölüm değerlerini taşır. Meta/video kimlikleri ayrıdır; başlık, liste sırası, bölüm sayısı veya Kitsu/MAL→IMDb/TMDb dönüşümüyle kimlik üretilmez. Nullable olmayan TMDb/Room anahtarı taşıyan mevcut sealed `PlaybackSubject` değiştirilmemiştir.
- `StremioIdentityMapper.animeEpisode` yalnız gerçek meta/video modelinden ham kimlik çıkarır; eksik/boş video id veya negatif değerler için kapanır, bilinmeyen sezon/bölümü doldurmaz. `AnimeEpisodeCompatibility.evaluate` kurulu addon'un etkinliğini, normalized namespace'in stored addon ile aynılığını ve addon.id ile fetched manifest.id eşliğini zorunlu kılar. Akış yetkisini katalog/meta varlığından veya `hasAnime`'den çıkarmaz; `manifest.permits` ile gerçek stream resource, rawType ve raw ID prefix kuralını uygular.
- Disabled provider, namespace/manifest uyuşmazlığı, stream açıklamasının bulunmaması, type/prefix uyuşmazlığı ve gerekli configuration ayrı blockerlardır. Required search değeri boş olamaz; seçenekli diğer required değerler beyan edilen seçeneğe eşleşmelidir. Bunlar geçici, çağırıcı sağlı değerlerdir; sunucu kimlik doğrulaması, oynatma izni ya da yeni kaynak configuration kalıcılığı değildir. Mevcut `catalog.isBrowsable` değiştirilmiyor.
- `AnimeStreamDiscovery` yalnız bu guard'lardan geçen explicit içerikte mevcut `StremioClient.fetchStreams` ve `StremioAddonStore.streamEndpoint` sınırını çağırır. Endpoint gerçek raw type ve opaque video id'yi kullanır; blocked durumlarda endpoint/client çağrısı yoktur. 15-s dış zaman sınırı ve iptal yayılımı vardır; HTTPS doğrudan `.mp4`/`.m3u8` metadata'yı sonuç olarak dönemez, oynatma yetkisi üretmez. Şu an UI/episode click/resolver/player/candidate registry'ye bağlı değildir.
- Stream path-segment boşluğu `%20` olur (`+` form-encoding kullanılmaz); edinilen video ID'si değiştirilmeksizin RFC path encoding uygulanır. Sayısal TMDb/IMDb akış kimliği, subtitle endpoint, source registry türleri, favorites ve progress yazıcıları değiştirilmemiştir.
- `PlaybackCandidateProviders.production()` fail-closed (`null`) kalır; yalnız identity/declaration/discovery altyapısı durmaktadır. Kalıcı Anime progress, Room tablo/şema değişimi, player authorization veya authorized-media decoder/subtitle E2E yoktur. Seals subject genişlemesi gelecek ancak ayrı canonical-persistence/namespace/privacy ve legal stream sözleşmeleriyle ele alınacaktır.

## 17. Kontrollü Anime bölüm oynatma köprüsü (ANIME-PLAYBACK-001A)

- Açık seçilen gerçek provider/catalog tipi/id ve sınırlı declared search/genre değerleri `AnimeDetailsActivity`'ye taşınır. Eski üç parçalı linkler yalnız meta gösterir; seçili catalog üstten sonradan tahmin edilemez. Etkin kurulu addon normalize URL/namespace, fetched manifest.id ve tam catalog id+type eşliği olmadan metadata/per-stream çağrısı yoktur. `show(meta)` sadece UI sunar, discovery veya player başlatmaz.
- `AnimeEpisodeAdapter` yalnız gerçek immutable `StremioMetaVideo` satırlarını bağlar. Precise video-memebership referansına ve nonblank video.id şartına göre `StremioIdentityMapper.animeEpisode` ile immutable `AnimeEpisodeIdentity` kurulur; başlık, row position veya absolute episode numarası kimlik değildir. `PlaybackSubject` Movie/Series equivalence/canonical TMDb key modelleri değiştirilmez.
- `AnimeEpisodeSelectionController` resource/type/prefix, provider enabled flags, normalized installed namespace ve declared configuration eligibility kontrollerini birinci sıraya koyar. `ownerProvider` production’da **null** döner; yalnız gelecek güvenilir owner onayından ya da izole owner fixture’ından exact `AnimePlaybackOwner` kabul edilir. Catalog/header veya URL sahipliği otomatik yasal yetki değildir; default giriş OWNER_REQUIRED olarak kapanır.
- `AnimePlaybackCandidateFactory` exact provider namespace, public-DNS/Direct HTTPS MP4-HLS doğrulaması, exactHost ownership ve `PlaybackHostRegistry`'de önceden açıkça var olan grant’i zorunlu kılar. Provider/CDN döndürdü diye host grant/register yapılmaz. Owner header baseline sonrasında bounded provider headers korunur; header varlığı grant üretmez. Tek aday typed handoff olur, çok aday mevcut D-pad StremioSourcePickerDialog’dadır; cancel/zero-source durumları açıkça ayrılır.
- `PlaybackSessionKind` ve `AnimePlaybackPayload` Movie/Series legacy ve Anime modunu ayrıştırır. Session ve candidate aynı immutable identity, ANIME resolver scope ve geçerli exact host yapılandırmasını taşır. `PlaybackSessionValidator` karışık/malformed/expired durumları player giriş ve denemesinde kapatır. UUID, in-memory-only transport, non-consuming valid reads/rotation, TTL=60sn, max8Session/max3Candidate korunur. `[PlaybackCandidateProviders.production()]` değişmez biçimde null kalır. Intent sadece opaque session token ve boundedtitle taşır, rawmedia/providerconfigURL'si yoktur.
- `AnimePlaybackResolver` seçilmiş direct media URI’yi aynı StreamVerifier/PolicyDataSource/ArchivePlayer/Media3 hattına thin adapterla iletir. Tekrar stream keşfi yapmaz, host izni sektirmeden yeniden ve yeni bir altyapı kodlamaz, IMDb/title/season subtype çevirmez, Animecross-provider subtitle aramaz. Klasik Film/Series streaming/fallback host davranışı ve actual first-frame+500ms advancement confirmation korunur.
- `BoundedPlaybackTransport` verifier HTTP ve Stremio JSON için ortak güvenlik tabanıdır: exact host HTTPS, public-DNS/privateIP blokajı, hiçbir unknown redirect hosta gitmeden (yeni host DNS sorgusu açmadan) 3 sınırla yönlendirme, downgradeengeli, cancellation/disconnect, headerbounds, secret headers case-insensitive ortakhost gezmesey engeli, timeout ve 1MiB bytecap. Açıkça varolan HTML/badMIME/invalidJSON reddedilir; yok content-Type durumunda yalnız valid boundedJSONparse yapılır, none code execution or auth grant yoktur. Eski one-parameterClient Lambda tarzı korunmuş, injectedDNSayrısecondaryconstructorilebirlikteproductionactualDNSkullanır.
- ArchivePlayer resume-loading/seek/moreprogressStore/Sink/saves/back/pause/stop/destroy/savedInstanceState/sérieprogress fallbackleri için Anime typed modu açıkça bariyerlidir. `resolvedConfirmed=true` olsa bile Anime sink çağrısı yapılmaz; it isnot'renderedfirstframe' certification. RealMedia/authorized owner content E2E remains future and blocked. Physicaldatastores (Roomv1/userregistry/preferences/favorite-history/progress) korunur. Future persistentkey sadece privacy-safe provider identity +rawType+rawMetaId+rawVideoId düşünülür; title/season/episode aux metadata'dır, yeni persistent tablestore yoktur.
- Cancellation/generation: exact pending input, samependingDPAD coalescing, selectednewvideo cancellation, stale-generation callback list, Backstop-cancellation andsame/objectsense focus restore. Committedlaunch App`onStop` ayrımıdır. OnStart sadece durmuş `anime_episode_loading` textini temizler/focussedexactcurrentselectedvideo returns; legitimate ownerrequired/security/unavailable/cancelled textleri korur. No silent late launch or new discovery solely for UI restoration.

## 18. Sağlayıcı yetki çekirdeği (AUTHORIZED-PROVIDER-001A)

- `AuthorityResolver`, `OwnerAuthorityEvidence` ve `OwnerAuthorityPath` sağlayıcı yetkisini fail-closed doğrular: normalize namespace, enabled addon, addon/manifest id+version eşitliği, catalog üyeliği, `manifest.permits("stream", …)`, compatibility, zorunlu kanıt alanları, source-revision ve configuration digest'leri, tek exact owner path ve exact `discoveryOrigin`. Reddedilen kanıt discovery'den önce durur.
- Kabul edilen kanıt yalnız yerel ve süreli `ScopedAuthorityLease` üretir; lease rol ayrımlı host kümeleri taşır (media/redirect/segment/key) ve `PlaybackHostRegistry` içinde `(ownerNonce, leaseId)` anahtarıyla tutulur. Register/validate/revoke/`invalidateByNamespace` API'leri wildcard, scheme ve path içeren host'ları reddeder; hiçbir lease veya grant diske yazılmaz.
- `PlaybackCandidate` authority referanslarını (`authorityLeaseId/Nonce/SourceRevision/ConfigurationDigest`) taşır; `PlaybackSessionValidator` karışık ya da malformed scoped/legacy oturumları reddeder ve player girişinde kapsamı yeniden doğrular. `AnimePlaybackOwner` ve `AnimePlaybackResolver` aday üretimi/çözümlemede lease'i zorunlu kılar; seçim sonrası ikinci discovery yapılmaz.
- `StremioAddonStore.onOwnerScopeInvalidated` yalnız başarılı ekleme/değiştirme, enable değişimi veya kaldırma sonrası tetiklenir; namespace invalidation ilgisiz legacy grant'leri korur. Stream path segmentleri artık `%20` ile kodlanır (`+` kullanılmaz).
- **Üretim kablolaması yoktur:** `ownerProvider = { null }`, `PlaybackCandidateProviders.production()` null, `setOwnerAuthorityPolicy` çağrısı ve production `AuthorityResolver` örneği bulunmaz. Gerçek medya oynatma bu nedenle hâlâ BLOCKED'dır; ayrıntı `docs/archive/AUTHORIZED-PROVIDER-001A-2026-12-10.md`.

### 18.1 Yetkilendirme deposu ve kanonik snapshot (AUTHORIZED-PROVIDER-001C)

- `ProviderAuthorizationRepository` tek üretim `OwnerAuthorityEvidenceProvider`'dır. Kanıt üretmek için **üçü birlikte** gerekir: geçerli consent, güncel kurulu exact kaynak ve bağımsız güvenilir entitlement. Consent tek başına entitlement değildir; manifest, enabled durumu, credential veya dönen stream URL'si yetki üretmez. Genel kurulum profilsiz ve kanıt kaynaksızdır, dolayısıyla hiçbir şeyi yetkilendirmez.
- `ProviderAuthorizationStore` `noBackupFilesDir` altında sürümlü, atomik ve fail-closed consent kaydı tutar; yalnız sır içermeyen niyet meta verisi saklanır (lease, nonce, URL, credential yok). Bozuk kayıt onarılmaz; iptal edilmiş consent aktif sayılmaz.
- `AuthorizedProviderProfile` manifestin kendi beyanından türetilemeyen, gözden geçirilmiş provider/issuer/host politikasını taşır.
- `CanonicalProviderSnapshot` deterministik ve değişmezdir: kimlik, add-on id/version, efektif manifest kapsamları, seçili katalog ve configuration generation bağlanır; configuration değerleri süreç-yerel HMAC ile temsil edilir ve ham sır saklanmaz.
- `StremioAddonStore` yalnız **başarılı** mutasyondan sonra süreç çapında invalidation yayınlar (ekle/değiştir, enable değişimi, kaldırma); ilgisiz sağlayıcılar ve legacy grant'lar korunur.
- Üretim kapısı kapalıdır: `PlaybackCandidateProviders.production()` null, production `setOwnerAuthorityPolicy` çağrısı ve Activity'ye bağlı `AuthorityResolver` yoktur. Player köprüsü, transport rolleri ve aktif playback iptali sonraki paketlerdedir (SEC-01, SEC-08…SEC-11).
### 18.2 Scoped player köprüsü (AUTHORIZED-PROVIDER-001D)

- `ScopedPlayerAdmission` oynatıcı sınırında salt-okunur kabul kararı verir: ANIME türü, tam resolver kimliği, anime identity ve dört scope referansının tamamı zorunludur; `candidateScopeValid` + `validScope` + `authorizedScopedHosts` ile exact host kümesi doğrulanır. Herhangi bir eksik/uyumsuz/süresi geçmiş/iptal edilmiş değer `null` döner.
- `ArchivePlayerActivity` ANIME oturumlarını yalnız bu kapıdan geçirir; başarısızlık `PlaybackFailureKind.SECURITY` ile fail-closed biter ve legacy global grant'a **düşmez**. Global registry'ye scoped host kopyalanmaz, wildcard/üretilmiş grant oluşturulmaz.
- ANIME dışı oturumlar (Film, Series, WEB, direct) önceki `authorizedHosts` yolunu birebir korur.
- Sınır: gerçek yetkili medya oynatma, aktif playback iptal/süre sonu (SEC-11) ve rol-duyarlı transport (SEC-08/09/10/12) sonraki paketlerdedir; üretim yetkilendirmesi kapalıdır.

### 18.3 Scoped discovery ve taşıma güvenliği (AUTHORIZED-PROVIDER-001E-1)

- `ScopedTransportPolicy` her isteği rol + canlı lease + header kapsamı ile kabul eder; bilinmeyen/çapraz rol ve kapsam dışı origin reddedilir. Discovery, media, redirect, segment ve key rolleri ayrıdır; exact-host eşleşmesi zorunludur.
- `AnimeStreamDiscovery` canonical snapshot, gözden geçirilmiş profil, güncel kurulu kaynak ve geçerli lease ile bağlanır; provenance'sız metadata'dan Anime adayı üretilmez (legacy grant yolu kapalı).
- `PolicyDataSource`/`BoundedPlaybackTransport` her Media3 isteğinde ve her redirect hop'unda scoped denetim uygular; hassas header'lar origin/rol dışına taşınmaz, HTTPS downgrade ve loop limitleri korunur.
- `PlaybackSecurity` IPv4/IPv6 adres sınıflarını ayrıştırır; bağlanılan peer adresi doğrulanan A/AAAA kümesiyle karşılaştırılır. İlk TCP bağlantısı ve platform TLS/pooling davranışı nedeniyle **SEC-09 tam kapanmış sayılmaz**.
- Sınır: üretim Anime oynatma hâlâ fail-closed (`production()` null), aktif playback iptali (SEC-11) ve yaşam döngüsü yarışları (SEC-15) 001E-2'ye bırakıldı. Cihaz smoke (2026-12-10) uygulama kararlılığını ve fail-closed davranışı doğruladı; DNS pinning/TLS/pooling davranışı doğrulanmadı.
### 18.4 Aktif oynatma iptali ve yaşam döngüsü (AUTHORIZED-PROVIDER-001E-2)

- `ScopedSessionLifecycle` lease başına monotonik süre sonu (`SystemClock.elapsedRealtime`) ve iptal edilebilir timer tutar; süre sonu ağ etkinliği olmadan da tetiklenir, gözlemci temizliği idempotenttir.
- `PlaybackHostRegistry` iptal/eviction olaylarını aktif oturumlara yayınlar; gecikmiş kayıtlar namespace generation ile reddedilir; grant anlık görüntüleri değişmezdir.
- İptalde `ArchivePlayerActivity` ana thread'de sunumu gizler, oynatıcıyı durdurur/bırakır, bekleyen işi iptal eder, veri kaynaklarını kapatır ve mevcut "kullanılamıyor" durumuna döner; stale callback yeni oturumu etkilemez.
- Uçuştaki ağ işleri (discovery, doğrulama, bağlantı hazırlığı, yanıt okuma) iptal edilir; stale sonuç aday üretemez. `AnimePlaybackOwner` tüm DNS doğrulamalarını aday oluşturmadan tamamlar ve dönüş öncesi yetkiyi yeniden doğrular.
- Sınır: gerçek çözülmüş/arabelleğe alınmış medya, Media3 renderer duruşu, gerçek socket/TLS iptali ve cihaz zamanlaması doğrulanmadı; milisaniye cinsinden duruş sınırı iddia edilmez (SEC-11/SEC-15 PARTIAL).
### 18.5 Sağlayıcı yetkisi ve kimlik bilgisi izolasyonu (AUTHORIZED-PROVIDER-001E-3)

- `ScopedCredentialPolicy` tek, büyük/küçük harf duyarsız beş sınıflı ayrım uygular: izinli protokol başlıkları, standart hassas başlıklar, sağlayıcının güvenilir konfigürasyonunun beyan ettiği özel kimlik başlıkları, bilinmeyen/sınıflandırılmamış (fail-closed) ve yasak/transport-kontrollü adlar.
- Kimlik bilgileri yalnız canlı, doğrulanmış sağlayıcı kimliği + konfigürasyon revizyonu + lease + tam origin + rol ile eklenir; sağlayıcılar arası, host'lar arası ve discovery↔media geçişi yoktur; wildcard ve global Anime kimlik bilgisi yasaktır.
- Redirect hedefi kabulü kimlik bilgisi kabulü değildir: redirect/segment/key isteklerine kimlik eklenmez, çıkarılan başlıklar sonraki hop'larda geri getirilmez.
- Sağlayıcı metadata'sı yalnız izinli protokol başlıkları ekleyebilir; kimlik başlığı ekleyemez, güvenilir değeri ezemez, hassas bir adı public'e çeviremez. Tanılar redakte edilir; kalıcı kimlik kaydı eklenmedi.
- Sınır: gerçek sağlayıcı/TLS/medya ve cihaz doğrulaması yapılmadı; SEC-07 ve SEC-13 PARTIAL kaldı, APE1-1 scoped kapsamda kapandı.
## 19. İlgili belgeler

- `docs/FilmHub_V3_Urun_ve_Teknik_Tasarim.md` (v0.2) — ürün/teknik hedef tasarımı.
- `docs/CURRENT_STATE.md` — güncel kısıtlar, checkpoint, bekleyen işler.
- `docs/VALIDATION_BACKLOG.md` — açık doğrulama kalemleri ve durum kodları.
- `docs/archive/INDEX.md` — tarihsel kayıt dizini;
  `docs/archive/PROJECT_STRUCTURE-through-2026-11-06.md` bu belgenin tam sürümünü (tarihsel anlatı
  dahil) saklar.
