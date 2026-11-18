# FilmHub — Hedef Mimari

**Status:** DESIGN APPROVED — IMPLEMENTATION NOT STARTED
**Sürüm:** 1.0 — 2026-11-12
**Durum:** Hedef mimari ve karar kaydı. Uygulama, test veya kabul beyanı değildir.
**Kapsam:** Android TV / Google TV, Android telefon ve tablet.
**İlgili belgeler:** `docs/CURRENT_STATE.md` (güncel operasyon), `docs/PROJECT_STRUCTURE.md` (yalnız uygulanmış mimari), `docs/FilmHub_V3_Urun_ve_Teknik_Tasarim.md` (V3 hedef/geçmiş kararları; kullanıcı kısaca `FILMHUB_V3.md` diyor), `docs/VALIDATION_BACKLOG.md` (açık testler).

> Bu doküman, POC-1, POC-2A, POC-2B, POC-2C ve POC-3 için son onaylanan kararları tek yerde toplar. Mevcut çalışan özellikler ile planlanan özellikler ayrı işaretlenmiştir. Yeni doküman eski dokümanların yerine geçmez; yalnız burada açıkça belirtilen kararlar, eski dokümanlardaki çelişen ifadelerin yerine geçer.

## 1. Nihai hedef ve kapsam

FilmHub, TV-first bir Android medya uygulamasıdır:

- TMDb, film ve dizilerin ana katalog/metadata kaynağıdır.
- Kullanıcı, Kaynaklar ekranından HTTPS kaynak URL’leri ekler; kaynak kayıt sistemi korunur.
- Bir film/dizi detayında, izinli ve desteklenen kaynaklarda film sayfası ve oynatıcı adayları keşfedilir.
- Oynat’a basıldığında yalnız yetkili ve doğrudan erişilebilir HLS/MP4 kaynağı mevcut Media3 oynatıcısıyla oynatılır.
- Kaynaksız TMDb içerikleri görüntülenebilir; ancak oynatılabilir sayılmaz.
- Kaynak yokluğu, player bulunması ve gerçek oynatma birbirine karıştırılmaz.

**Kapsam dışı (bu hedef sürüm):**
- Rapidvid benzeri opak JavaScript oynatıcılardan otomatik medya çıkarma; bu **henüz doğrulanmamıştır** ve çözülmüş sayılmaz.
- DRM kırma, erişim kontrolü/oturum aşma, yetkisiz anahtar veya token edinme, WebView ağ koklama.
- Keyfi siteleri izinsiz/robots dışı otomatik tarama.
- Cihazlar arası senkronizasyon, QR yönetimi, DASH, yeni bir oynatıcı.

## 2. Mevcut sistem — hedef sistem

| Alan | Bugün uygulanmış | Hedef |
|---|---|---|
Ana katalog | Kaynak katalogları + `VerifiedCatalogue`; TMDb yalnız lookup/zenginleştirme | **TMDb ana katalog**; kaynak katalogları ikincil |
TMDb kimliği | Yalnız film arama/poster/tür zenginleştirme | Film/dizi ayrık kimlik: `tmdb:movie:<id>`, `tmdb:tv:<id>` |
Kaynak ekleme | Archive/Tilvids/M3U/HLS; HTML site URL’si reddedilir | Her geçerli HTTPS URL kaydedilir; adaptör opsiyonel |
Kaynak durumu | Tür + “Oynatma kontrol edilmedi” | Ayrı erişim/arama/oynatma durumları |
Keşif | Yok; `SourceSearchActivity` katalog araması | TMDb detayından çoklu kaynak keşfi (POC-2C) |
HTML ayrıştırma | `ContentScraper` yalnız sınırlı `iframe src` | POC-2A + POC-2B; `data-src`, JW sınıflandırma |
Playback resolver | Yok; doğrudan `MediaItem.fromUri` | Yetkili resolver + `ResolvedPlayback` + Media3 |
Doğrulama | `PlayabilityCoordinator` kaynak satırı probe’u | HTTP `STREAM_VERIFIED` + Media3 `PLAYBACK_CONFIRMED` ayrı |
Altyazı | Panel/tercihler uygulanmış | Korunur; yeni akışta aynı panel |
Favori/ilerleme | Room v1 `watch_history`; `archive:*`; `SourceProgressStore` | Aynı tablo; `tmdb:*` additive; eski veri korunur |
Oynatıcı | `ArchivePlayerActivity`, `VideoPlayerActivity`, `ExoPlayerManager` | Korunur; yalnız header’lı medya girişi eklenir |

## 3. Karar otoritesi ve eski dokümanlarla çelişkiler

Aşağıdaki noktalarda bu doküman geçerlidir; eski ifadeler tarihsel kayıt olarak kalır:

| Eski karar (V3/önceki POC) | Yeni karar |
|---|---|
V3 §5: “Ana katalogda yalnız doğrulanmış oynatılabilir içerik görünür.” | **TMDb ana kataloğu tüm metadata’yı gösterir**; oynatma ayrı kapıdır. Kaynaksız içerik görünür, “oynatılabilir” işaretlenmez. `VerifiedCatalogue` kaynak satırları için korunur. |
V3 §2/§10: URL ekleme sınırlı katalog analizi yapar; ek site adaptörleri sonraki aşama. | **Geçerli HTTPS URL adaptörsüz de kaydedilir**; otomatik ağ işlemi yalnız yetkili/desteklenen kaynakta. Yetkili site adaptörleri POC-2C kapsamındadır. |
V3 §8/§10: kalıcı model/Room migration önce… | TMDb anahtarları **mevcut Room v1 `watch_history` tablosuna** eklenir; yeni tablo/şema varsayılmaz. Şema değişikliği gerekirse ayrı, additive migration planlanır. |
Önceki POC-3: `PLAYABLE` HTTP ön doğrulamasıydı. | **`STREAM_VERIFIED`** yalnız HTTP manifest/segment ön doğrulamasıdır; **`PLAYBACK_CONFIRMED`** Media3 gerçek oynatma kanıtıdır. |
Önceki POC-2C: 12 sn toplam hedef. | **15 sn global discovery deadline**; p95 değerleri ölçülmüş sonuç değil hedeftir. |
V3 §2: başlangıç adaptörleri yalnız Archive/Tilvids/M3U/HLS, keyfi URL vaadi yok. | Bu sınır korunur: **yalnız izinli/allowlist’li site adaptörleri**; keyfi siteler otomatik taranmaz. |

> `PROJECT_STRUCTURE.md` uygulanmış mimariyi anlatır; bu dokümandaki yeni sınıflar uygulanana kadar oraya “mevcut” olarak yazılmaz.

## 4. TMDb merkezli katalog

### 4.1 Veri katmanı
- Mevcut `TmdbClient` yeniden kullanılır; yeni `TmdbCatalogRepository` trending/popular/discover/arama/detay (film + dizi) sağlar.
- Modeller: `TmdbTitle` (film/dizi), `TmdbDetails`, `TmdbSeason`, `TmdbEpisode`.
- Dil `tr-TR`; görsel URL’leri mevcut image tabanı; TTL’li bellek içi cache.
- Yeni bağımlılık yok.

**Film/dizi keşif ayrımı:** Film ve dizi keşfi ayrı akışlardır; tek `MovieQuery` ile karıştırılmaz. Film eşleştirmesi başlık/orijinal başlık + yıl + `tmdb:movie:<id>` üzerinden yapılır. Dizi eşleştirmesi seri başlığı/orijinal başlık + ilk yayın yılı ile; sezon eşleştirmesi sezon numarası + bölüm sayısı ile; bölüm eşleştirmesi sezon/bölüm numarası + bölüm adı/yayın tarihi ile yapılır. Sezon 0 (special), absolute-numbering ve normal sezon-bölüm numaralandırması ayrı tutulur; yalnız başlık benzerliğiyle bölüm eşleştirilmez, belirsizlik kullanıcı onayına gider. İlk geliştirme yalnız **film keşfi ve film oynatımını** kapsar; dizi metadata/detay ve bölüm ilerleme anahtarları tasarımda korunur, ancak dizi keşfi/oynatımı film hattı tamamlandıktan sonraki aşamaya bırakılır ve o zamana kadar “oynatılabilir” sayılmaz.

### 4.2 Ana ekran
- Keşfet/Filmler/Diziler rafları TMDb’den beslenir.
- Kaynak rafları ayrı “Kaynaklar” yüzeyinde korunur; iki katalog UI’da karışmaz.
- `VerifiedCatalogue` yalnız kaynak oynatma kanıtı için kullanılır; TMDb metadata oraya yazılmaz.

### 4.3 Detay
- Yeni TMDb detay yüzeyi (`TmdbDetailsActivity`/`TitleDetailsActivity`): metadata her zaman görünür.
- Kaynak/aday yoksa **Oynat kapalı**; “Kaynak bulunamadı” gösterilir.
- `FILM_FOUND`, `PLAYER_FOUND`, `MEDIA_UNRESOLVED`, `STREAM_VERIFIED`/`PLAYBACK_CONFIRMED` ayrı gösterilir.
- Kaynaksız içerik “oynatılabilir” olarak işaretlenmez.

### 4.4 Favori, ilerleme, Listem
- Mevcut Room v1 `watch_history` tablosu korunur; **yeni tablo yok**.
- Anahtarlar:
  - Film: `tmdb:movie:<id>`
  - Dizi: `tmdb:tv:<id>`
  - Bölüm: `tmdb:tv:<id>:s<SS>e<EE>`
- Favori film/dizi satırında; bölüm satırı favori değildir.
- İlerleme: `currentPosition` Room’da; süre/fraction mevcut SharedPreferences deseniyle TMDb anahtarına yazılır; `SourceProgressStore` doğrudan kaynak oynatması için korunur.
- Eski `archive:*` kayıtları silinmez; okuma sırası `tmdb:*` → yoksa eşleşen `archive:*`.
- Listem: `archive:*` + `tmdb:movie:*` + `tmdb:tv:*` birleşik; DAO’ya additive sorgular.

## 5. Kaynak kayıt sistemi (korunur)

- `SourceRegistryStore` tek kaynak defteridir; ikinci bir kaynak yönetim sistemi kurulmaz.
- `HomeSource` genişletilir: `provider=WEB`, opsiyonel `adapterId`, durum alanları.
- `HomeProvider` mevcut dört değere ek olarak `WEB` alır; persist edilen eski kayıtlar bozulmaz, bilinmeyen değer güvenli fallback’tir.
- `HomeProvider` 14 dosyada kullanıldığı için tüm `when` noktaları güncellenir; `WEB` POC-2C’de katalog/oynatma hattına sokulmaz.
- Kaynak URL’si, enable/disable, revision, health ve adapter bilgisi aynı defterde tutulur.
- Kaynak kaldırma favori/ilerleme silmez.

## 6. URL ekleme ve sağlık kontrolü

### 6.1 Kaydetme
- Geçerli HTTPS URL her durumda kaydedilebilir; **adaptör bulunmaması kaydı engellemez**.
- URL kaydetmek ile otomatik ağ işlemi yapmak ayrı yeteneklerdir.
- Adaptörsüz/izinsiz kaynakta otomatik arama, katalog taraması veya site isteği yapılmaz.
- Kaynak eklenirken yalnız hafif erişim/destek kontrolü: adaptör varsa tek health isteği; yoksa yalnız kayıt. Detayda `reachability=UNKNOWN` ise §6.2’deki tek kontrollü health adımı uygulanır; bu, kayıt sırasındaki kontrolün tekrarı değil, yalnız hâlâ bilinmeyen durum içindir.

### 6.2 Durum modeli (bağımsız alanlar)

| Alan | Değerler |
|---|---|
`reachability` | `UNKNOWN`, `REACHABLE`, `UNREACHABLE`, `BLOCKED` |
`autoSearch` | `UNKNOWN`, `SUPPORTED`, `UNSUPPORTED`, `DISALLOWED` |
`permission` | `UNKNOWN`, `GRANTED`, `DENIED` |
`playback` | `UNVERIFIED` (varsayılan), `DIRECT_SUPPORTED`, `UNSUPPORTED`, `AUTH_REQUIRED` |
`adapterId` | nullable |

UI etiketleri:
- Site erişilebilir → `reachability=REACHABLE`
- Otomatik arama destekleniyor → adaptör + `permission=GRANTED` + `autoSearch=SUPPORTED`
- Otomatik arama desteklenmiyor → adaptör yok / `UNSUPPORTED`
- Erişim engellendi → `BLOCKED` (401/403/robots)
- Video oynatma henüz doğrulanmadı → `playback=UNVERIFIED`

Aynı kaynakta birden fazla etiket aynı anda görünebilir.

**`reachability=UNKNOWN` davranışı:** İzinli (`permission=GRANTED`) ve destekli (`autoSearch=SUPPORTED`) kaynakta erişim durumu bilinmiyorsa, detay açılışında **tek, sınırlı bir health kontrolü** yapılır (HEAD/GET, kısa timeout, redirect/SSRF kuralları). Yalnız bu kontrol başarılıysa arama başlar; başarısızsa kaynak `UNREACHABLE`/`TIMEOUT` olur ve o oturumda arama yapılmaz. Kontrol, katalog taraması değildir; otomatik tekrar/backoff dışında yeniden denenmez. `UNKNOWN`, kaydetmeyi engellemez ve oynatılabilirlik anlamına gelmez. Adaptörsüz/izinsiz kaynakta bu kontrol bile başlatılmaz.

## 7. Film detayında çoklu kaynak keşfi (POC-2C)

### 7.1 Akış
```
TMDb detay
 → MovieQuery(tmdbId, mediaType, title, originalTitle, year, aliases)
 → yalnız autoSearch=SUPPORTED + permission=GRANTED + erişilebilir kaynaklar
 → SiteAdapter.search → film sayfası adayları
 → MovieMatcher → doğru film
 → POC-2A film sayfası → iframe/player URL
 → POC-2B player sınıflandırma
 → FILM_FOUND / PLAYER_FOUND / MEDIA_UNRESOLVED / NO_MATCH / hata
```

Bu akış **film** keşfi içindir; dizi keşfi ayrı `TvQuery`/sezon-bölüm akışıdır ve ilk geliştirme kapsamına girmez (§4.1).

### 7.2 Durumlar (birbirine karışmaz)
| Durum | Anlam |
|---|---|
`FILM_FOUND` | Doğru film sayfası; player yok |
`PLAYER_FOUND` | Player sayfası/iframe var; medya belirsiz |
`MEDIA_UNRESOLVED` | Player var; `av()`, JS, opak config; doğrudan medya yok |
`STREAM_VERIFIED` | HTTP manifest/segment ön doğrulaması; gerçek oynatma değil (eski metinlerde “PLAYABLE” deniyordu) — **yalnız POC-3** |

### 7.3 Global deadline ve eşzamanlılık
- Küresel discovery deadline **15 sn**; detay açılışında başlar.
- Host kuyruğu beklemesi ve yeniden denemeler bu süreye dâhildir.
- `Cg=4` global eşzamanlı istek; `Ch=1` host başına.
- Kaynak başına aşama bütçeleri: arama 2.0 sn, film sayfası 1.5 sn, player 1.5 sn; toplam `B=5.0 sn`.
- Dalga: `ceil(10/4)=3`; en kötü `3×5=15 sn`.
- **Hesap sınırı:** `ceil(10/4)×5` yalnız **bağımsız kaynaklar ve boş host kuyrukları** için ideal üst sınırdır. Aynı hostta birden çok kaynak varsa `Ch=1` kuyruğu dalga içinde beklemeye yol açar; 15 sn içinde **tamamlanan kaynak sayısı** azalabilir. Global deadline değişmez; süre dolunca kalanlar `TIMEOUT` olur.
- İlk film sonucu ≈3.5 sn, ilk player ≈5.0 sn; p95 ≤12 sn **hedef** (ölçülmedi).
- Sonuçlar kaynak bazında `StateFlow` ile akar; tüm kaynakların bitmesi beklenmez.
- Deadline’da kalan kaynaklar `TIMEOUT`; ekrandan çıkışta tüm işler iptal.

### 7.4 Eşleştirme
- Normalizasyon: Türkçe `İ/I/ı`, diakritik, noktalama, “The/A” farkları.
- Sıra: TMDb orijinal ad + yıl → yerel ad + yıl → alias + yıl → yıl ±1.
- Skor ≥75 otomatik; 50–74 kullanıcı onayı; <50 red.
- Remake/yıl uyuşmazlığı sessizce kabul edilmez; çoklu yüksek skor `AMBIGUOUS_MATCH`.

### 7.5 Cache ve hata
- Anahtar: `(tmdbKey, sourceKey, adapterVersion)`.
- TTL: arama 15 dk, film/player 10 dk, negatif 3 dk.
- Kaynak revizyonu/disable → invalidation.
- Yalnız metadata/URL; HTML gövdesi, token, cookie saklanmaz.
- Hatalar: `UNSUPPORTED`, `UNAUTHORIZED`, `ROBOTS_DISALLOWED`, `HTTP_401/403/404/429/5xx`, `TIMEOUT`, `JS_REQUIRED`, `NO_MATCH`, `AMBIGUOUS_MATCH`, `NO_PLAYER`, `MEDIA_UNRESOLVED`, `PARSE_ERROR`.
- 429’da `Retry-After`; 401/403/robots’ta retry yok; 5xx/network’te tek retry.

## 8. POC-2A / POC-2B — HTML ve oynatıcı ayrıştırma

### 8.1 POC-2A — Film sayfası
- Çıktı: `title`, `year?`, `posterUrl?`, `iframeCandidates[]`, `playerPageUrl`, `playerKindHint`.
- Başlık `h1` metninden (iç `<a>` dâhil); `h1.film-title` zorunlu değil.
- Yıl breadcrumb’dan (`/yil/YYYY-filmleri` veya “YYYY Filmleri”); **JSON-LD `datePublished` kullanılmaz**.
- Afiş `picture img[src]`/`data-src`; `div.poster` zorunlu değil.
- iframe: `#plx iframe` öncelikli, sonra genel; `src → data-src → data-lazy-src`; HTTPS; göreli çözüm.
- F3 parçasında başlık/yıl/afiş `null`; test bunları beklemez.

### 8.2 POC-2B — Player sayfası
- Çıktı: `playerKind` (`JW_PLAYER`, `HTML5_VIDEO`, `JS_CONFIG`, `UNKNOWN`), `streamTypeHint`, `resolutionStatus`, `subtitleHint`.
- JW/`window._p8`/`jwSetup`/harici script tespiti; script çalıştırılmaz.
- `file: av(...)` → `MEDIA_UNRESOLVED`; çözme/JS eval yok.
- F2: `JW_PLAYER` + `MEDIA_UNRESOLVED`; F4/F5: `JW_PLAYER` + HLS tür ipucu + `MEDIA_UNRESOLVED`.
- Oynatıcı kanıtı varken `NO_PLAYER` PASS değildir.
- **Harici oynatıcı host’u ayrı kapıdır:** Film sayfasının iframe ile yönlendirdiği host (örn. `rapidvid.org`) kendi güvenlik/izin/allowlist kaydına tabidir; ilk site adaptörünün izni ikinci domaine otomatik aktarılmaz. Player host’u izinli değilse istek yapılmaz; `PLAYER_FOUND`/`UNSUPPORTED` olarak raporlanır.

### 8.3 Fixture gerçekleri
- F1: `#plx iframe[data-src]` → `/vx/v1x4cd8615f`; başlık “Aile Planı”; yıl 2023; `datePublished=2026` decoy.
- F3: yalnız `/vod/v1x067190ed` iframe parçası.
- F2/F4/F5 sanitize edilmiş; F4/F5 `av()` opak; doğrudan `.m3u8` yok.
- Parser ve fixture testleri **henüz uygulanmadı**; yalnız tasarım/veri doğrulaması yapıldı.

## 9. POC-3 — Playback Resolver ve Media3

### 9.1 Candidate
`PlaybackCandidate`: `candidateId`, `sourceKey`, `tmdbKey`, `pageUrl`, `playerPageUrl`, `playerKind`, `capability`, `resolverId?`, `authorization`, `subtitleHints`, `priority`, `state`.

**Oynat aktif:** yetkili resolver var ve `authorization=GRANTED`; ön doğrulama (`STREAM_VERIFIED`) veya `PLAYBACK_CONFIRMED` şartı aranmaz.

### 9.2 Durumlar
| Durum | Anlam |
|---|---|
`RESOLVED` | Güncel medya URL’si alındı |
`STREAM_VERIFIED` | Yalnız HTTP manifest/segment ön doğrulaması |
`STARTING` | Media3 prepare |
`FIRST_FRAME` | İlk video karesi |
`PLAYBACK_CONFIRMED` | İlk kare + `isPlaying` + konum ilerlemesi |
`PLAYBACK_FAILED` | Media3/ilk kare/konum hatası |
`AUTH_REQUIRED` | 401/403/izin yok |
`DRM_REQUIRED` | Lisanslı DRM |
`UNSUPPORTED_ENCRYPTION` | Bilinmeyen şifreleme |
`MEDIA_UNRESOLVED` | Doğrudan medya yok |
`UNSUPPORTED_EMBED` | Opak/iframe-only player |

Ses, 30 sn kesintisizlik ve seek ayrı kanıtlardır; `PLAYBACK_CONFIRMED` bunları otomatik kapsamaz.

### 9.3 Resolver / medya
- `PlaybackResolver`: `DirectUrlResolver`, `ProviderApiResolver` (yetkili API).
- `ResolvedPlayback`: `uri`, `mime`, `headers`, `expiresAt`, `subtitles`, `drm?`.
- MIME: sağlayıcı → content-type → uzantı; belirsizse fail.
- Token yalnız bellekte; `expiresAt-30 sn`; 401/403’te bir kez yenileme; sonra `AUTH_REQUIRED`.
- `ProviderAuthorization` (entegrasyon izni) ile `TokenLease` (oynatma anındaki geçerlilik) ayrı modellerdir; keşifte token alınmaz.
- Header’lar oynatma oturumuna özel; `Authorization`/`Cookie` farklı host redirect’inde düşürülür; HTTPS→HTTP yasak.

### 9.4 HLS şifreleme ve segment
- **Tüm HLS URL sınıfları ayrı kontrol edilir:** ana manifest, alt/variant manifest, segment, `EXT-X-KEY`/`EXT-X-SESSION-KEY` URI’si ve her redirect hedefi kendi host/izin/SSRF ve hassas-header politikasına tabidir. Ana manifestin izni alt veya farklı CDN host’una otomatik taşınmaz.
- Her istekte HTTPS zorunlu; host allowlist/`permission=GRANTED`; `Authorization`/`Cookie` yalnız ilk origin veya açıkça izinli CDN’e; cross-host redirect’te düşürülür; downgrade yasak; en fazla 3 redirect.
- `ENCRYPTION_NONE`
- `AES_128_STANDARD`: standart HLS AES-128; anahtar yetkili/erişilebilirse oynatılabilir; anahtar isteği auth/SSRF kurallarına tabi.
- `DRM_LICENSE_REQUIRED`: SAMPLE-AES/Widevine/PlayReady/lisans URL’si → yalnız sağlayıcı lisansıyla; aksi hâlde oynatma yok.
- `UNSUPPORTED_ENCRYPTION`: bilinmeyen METHOD/KEYFORMAT.
- Segment: HEAD 405 ise FAIL değil; sınırlı GET/Range; 200/206; `text/html`/`application/json` → `INVALID_CONTENT_TYPE`; tam segment indirilmez.

### 9.5 PlayabilityCoordinator / Media3
- `PlayabilityCoordinator`’ın probe/TTL/evidence mantığı `ResolvedPlayback` için ince bir `verifyResolved` adaptörüyle kullanılır; Archive akışı değişmez.
- `VerifiedCatalogue` yalnız kaynak kataloğu içindir; TMDb metadata oraya yazılmaz.
- `ExoPlayerManager` korunur; yalnız oturuma özel `DataSource.Factory`/`MediaItem` girişi eklenir.
- `ArchivePlayerActivity` ve `SubtitlePreferences`/`ArchiveSubtitleState` korunur.

### 9.6 Fallback
- Aday başına 1 deneme; toplam en fazla 3.
- Otomatik geçiş sınırı **`PLAYBACK_CONFIRMED`**’dir. `FIRST_FRAME` tek başına sınır değildir: ilk kare görülse bile konum ilerlemiyorsa, `isPlaying` doğrulanamıyorsa veya oynatma durumu kurulamıyorsa (ör. ilk kareden sonra 3 sn içinde ilerleme yok) `PLAYBACK_FAILED` sayılır ve sonraki adaya geçilebilir.
- Geçiş yalnız resolve/verify/`PLAYBACK_CONFIRMED` öncesi `PLAYBACK_FAILED` durumunda; `AUTH_REQUIRED`/`DRM_REQUIRED` aynı nedenle tekrar denenmez.
- `PLAYBACK_CONFIRMED` sonrası otomatik geçiş yok; konum korunur.

## 10. Altyazı, favori, geçmiş, TV kumandası

- Altyazı paneli ve tercihleri mevcut `ArchivePlayerActivity` üzerinde korunur.
- Altyazı seçimi içerik anahtarına bağlıdır; kaynak değişince eski dosya taşınmaz.
- Favori/ilerleme: aynı Room v1 tablosu; `tmdb:*` additive; `archive:*` ve `SourceProgressStore` korunur.
- Dizi bölüm anahtarları ayrıdır; `tmdb:tv:<id>:s01e02` ile seri anahtarı çakışmaz.
- TV: D-pad odaklama, geri dönüşü, yükleniyor/hata/fallback durumları; dokunmatik ve TalkBack ayrı açık testlerdir.

## 11. Test planları ve PASS/FAIL

### POC-1 — HLS oynatma (cihaz)
| Test | Durum |
|---|---|
Açılış, ilk kare | **PASS** (TV emülatörü, Mux HLS) |
Oynat/duraklat | **PASS** |
30 sn kesintisiz | **PASS** (kare farkı + hata yok) |
Kalite menüsü/varyant | **PASS** |
Ses izi | **PASS (iz)**; gerçek ses çıkışı **NOT VERIFIED** |
~5 dk seek | **PARTIAL** (konum göstergesi yok) |
Tam ekran | **PARTIAL** (activity tam ekran; ayrı kontrol yok) |
Media3 olay logları | **PARTIAL** (uygulama listener logu yok) |

Kanıt: `app/build/poc-device/poc1_02_firstframe.png`, `poc1_11_quality.png`, `poc1_08_after_seek.png`, `logcat_poc1.txt`, `audio_state.txt`.

### POC-2A/2B — Parser (henüz test edilmedi)
PASS: F1 data-src + başlık + yıl 2023 + poster; F3 iframe; F2 `JW_PLAYER`+`MEDIA_UNRESOLVED`; F4/F5 `JW_PLAYER`+HLS ipucu+`MEDIA_UNRESOLVED`; F3 başlık/yıl null; ağ isteği 0.
FAIL: `data-src` kaçar; JW varken `NO_PLAYER`; yanlış yıl (`datePublished`); canlı istek.

### POC-2C — Discovery
PASS: 10 kaynak; `Cg≤4`; 15 sn deadline; bir timeout diğerlerini durdurmaz; durumlar ayrı; cache TTL/invalidation; iptal; izinsiz kaynak taranmaz.
FAIL: tüm kaynakları beklemek; deadline aşımı; `PLAYER_FOUND`’u oynatılabilir saymak; cache’te token/HTML.

### POC-3 — Resolver/Media3 (kontrollü/lisanslı)
PASS: yetkili resolver → `STREAM_VERIFIED` → `PLAYBACK_CONFIRMED` (ilk kare + isPlaying + konum), ses/seek ayrı; 401/403 `AUTH_REQUIRED`; DRM tespiti; segment HEAD fallback; fallback max 3; altyazı/favori/geçmiş korunur.
FAIL: doğrulamasız oynatma; erişim aşma; yeni player; veri kaybı; sınırsız fallback; özel ağa otomatik istek.

**Kanıt:** numaralı ekran görüntüleri, logcat/Media3 hataları, sunucu istek logları (header maskeli), manifest/segment durumları, Room kayıtları; tek ekran görüntüsü tek başına ses/seek/30 sn kanıtı değildir.

## 12. Güvenlik ve sağlayıcı izinleri

- URL kaydetme ile otomatik ağ işlemi ayrıdır; kaynak kaydı tek başına izin değildir.
- Otomatik işlem yalnız `permission=GRANTED` + allowlist adaptör + robots uyumu.
- 10.0.2.2 yalnız debug/test sunucusu; üretimde localhost/özel/link-local/credential’lı URL ve HTTPS→HTTP redirect yasak.
- SSRF: çözümlenen host/IP ve redirect zinciri doğrulanır; max 3 redirect; hassas header’lar cross-host’ta düşürülür.
- Token/cookie loglanmaz, diske yazılmaz; sağlayıcı sözleşmesi dışında oturum üretilmez.
- DRM/erişim kontrolü aşma yok; opak JS player otomatik çözülmez.
- Kaynak adaptörü yalnız yazılı izin/ToS kaydı varsa etkinleşir.

## 13. Henüz çözülmemiş riskler

- Rapidvid benzeri opak JS oynatıcılardan otomatik medya çıkarma: **çözülmedi, kapsam dışı**.
- Yetkili sağlayıcı API’leri/izinleri ve test kimlikleri yok.
- DRM lisanslı oynatma yalnız tespit düzeyinde; lisans entegrasyonu yok.
- 15 sn/p95 performans hedefleri ölçülmedi.
- TMDb ana katalog UI’si, API kotası ve Türkçe veri kalitesi doğrulanmadı.
- `data-src`/JW parser ve fixture testleri henüz uygulanmadı.
- TMDb favori/ilerleme birleşik Listem UI’si uygulanmadı.
- Gerçek ses çıkışı, kesin seek ve Media3 olay logları cihazda tam kanıtlanmadı.
- SSRF/DNS rebinding, CDN header davranışı ve token yenileme sağlayıcıya özgü doğrulanmalı.

## 14. Aşamalı geliştirme planı

| Aşama | İş | Çıkış ölçütü |
|---|---|---|
0 | Bu doküman ve kararlar | Onay |
1 | POC-2A/2B parser + fixture testleri | F1/F2/F3/F4/F5 PASS; regresyon |
2 | Kaynak modeli `WEB`, durum alanları, URL kaydı/health | Adaptörsüz kayıt; destekli health; migration |
3 | TMDb katalog/detay + `tmdb:movie/tv` anahtarları, favori/ilerleme | Kaynaksız detay; eski veri korunur |
4 | POC-2C adaptörler/matcher/cache/15 sn discovery | 10 kaynak testi; durum ayrımı |
5 | POC-3 resolver/verification/Media3 | Kontrollü HLS/MP4; `PLAYBACK_CONFIRMED`; fallback |
6 | TV/telefon cihaz kabulü | PASS/FAIL kanıtları; açık riskler |
7 | Dizi keşfi + sezon/bölüm oynatımı | Film hattı ve TV kabulü yeşil; ayrı dizi eşleştirme/ilerleme testleri |

**Genel kural:** “UYGULAMAYA GEÇ” talimatı olmadan kod, test, APK veya commit yok. Her aşama tamamlanmadan sonraki aşama “tamamlandı” sayılmaz. Dizi oynatımı ilk geliştirme kapsamında değildir; Phase 7’ye kadar dizi içerikleri metadata/detay olarak görünebilir ama oynatılabilir sayılmaz.

## 15. Kontrol tablosu

### Geliştirmeye hazır (tasarım onaylı)
| İş | Not |
|---|---|
POC-2A/2B parser + fixture testleri | F1–F5 verisi hazır; kod yok |
POC-2C kaynak durum modeli + URL kaydı | `WEB` provider, adaptörsüz kayıt |
TMDb katalog/detay + `tmdb:*` anahtarları | Mevcut Room tablosu; additive |
Discovery 15 sn deadline / cache / matcher | 10 kaynak, Cg=4 |
POC-3 aday/state/resolver/Media3 | `STREAM_VERIFIED` + `PLAYBACK_CONFIRMED` |
Header/token/redirect güvenliği | Oturuma özel DataSource |
Fallback + altyazı/favori/geçmiş | Max 3 aday; eski veri korunur |

### Test ön koşulları
| Ön koşul | Durum |
|---|---|
POC-2A/2B parser uygulaması | Eksik |
POC-2C/TMDb UI uygulaması | Eksik |
Yetkili sağlayıcı API sözleşmesi/kimlik | Sağlanmalı |
Kontrollü HLS/MP4 + AES-128 test sunucusu | Kurulmalı |
DRM tespit fixture’ı | Gerekli |
TV emülatörü, logcat, Room doğrulama | Mevcut |
Hukuki izin/allowlist | Sağlanmalı |

### Açık kararlar
| Konu | Durum |
|---|---|
Rapidvid opak JS otomatik çözümü | **Kapsam dışı, çözülmedi** |
DRM lisanslı oynatma | Sağlayıcıya bağlı; yalnız tespit |
TMDb API anahtarı/kota/atıf | Netleşmeli |
Adaptör allowlist’i ve site izinleri | Netleşmeli |
p95/15 sn ölçümü | Yapılmadı |
SSRF/DNS rebinding testleri | Yapılmadı |
Favori/ilerleme birleşik Listem UI | Uygulanmadı |
Gerçek ses/seek/TalkBack | Kısmi/cihaz testi |

