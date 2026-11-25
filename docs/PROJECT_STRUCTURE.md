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
| `data/tmdb` | İsteğe bağlı TMDB zenginleştirme istemcisi ve deposu |
| `data/library` | Archive + TMDb film/dizi favorilerinin tek Listem sıralaması |
| `data/model` | Mevcut medya/sezon/bölüm modelleri |
| `database` | Room veritabanı ve izleme geçmişi |
| `player` | Media3 sarmalayıcı ve parça (ses/altyazı) denetimleri |
| `scraper` | Jsoup/WebView tabanlı içerik çözümleyici ve akış çözücü |
| `ui` | Kök ekranlar, kaynak yönetimi/sonuçları, oynatıcı, ayarlar, ortak adaptörler |
| `ui/catalog` | Ana sayfa, bölümler, kaynak rafları, arama, doğrulanmış katalog |
| `ui/archive` | Arşiv kataloğu, detay, listem, oynatıcı, kart görselleri, niyet sabitleri |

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

## 13. İlgili belgeler

- `docs/FilmHub_V3_Urun_ve_Teknik_Tasarim.md` (v0.2) — ürün/teknik hedef tasarımı.
- `docs/CURRENT_STATE.md` — güncel kısıtlar, checkpoint, bekleyen işler.
- `docs/VALIDATION_BACKLOG.md` — açık doğrulama kalemleri ve durum kodları.
- `docs/archive/INDEX.md` — tarihsel kayıt dizini;
  `docs/archive/PROJECT_STRUCTURE-through-2026-11-06.md` bu belgenin tam sürümünü (tarihsel anlatı
  dahil) saklar.
