# Proje yapısı ve doğrulama kaydı

## Güncel çalışma kararı ve ertelenen doğrulamalar

**En son talimat:** Test/PO ajanları ve yeni APK üretimi tekrar askıda. QA006'nın çalıştırdığı seek ve medya hata/Retry kontrolleri geçti; son PO değerlendirmesi ve son TV emülatörünün kapatılması kesinti nedeniyle bekliyor. Kısa güncel kayıt [CURRENT_STATE.md](CURRENT_STATE.md) içindedir. Aşağıdaki onay ve "devam ediyor" ifadeleri önceki aşamaların tarihsel kaydıdır; otomatik devam izni değildir.

**Son durum:** Kullanıcı güncel APK üretimini ve emülatör testlerini onayladı. Debug derleme15s başarılı; kurulu/üretilen SHA256 aynı: `278758F1A29892E3CA538E28B3D2D153251A5188C508B34BDBB9A2BF2975C666`. Bağımsız QA005, API30 TV ve API35 telefon/tablet düzeninde çalıştırılan katalog/arama/ayrıntı/geri dönüş, native video, FIT/ZOOM, döndürme ve bağlantı kaybı sonrası Retry kontrollerini geçti. İlk TV odak raporu, kontrol zaman aşımından sonra alınan XML'e bağlı yanlış bulgu olarak yeniden üretilemedi; Developer ve yeni Tester kumandayla ZOOM/FIT/Geri çalışmasını ayrı doğruladı, odak kodu değiştirilmedi. Test ayarları geri alındı, ilk iki izole oturum kapatıldı.

Son PO incelemesi tam kabulü medya oynatma hata/Retry ve ses/fiziksel cihaz kanıtı eksikliğiyle BLOCKED bıraktı. QA006 aynı APK'yla kalan uygulanabilir maddeleri (kumandayla seek, medya hatası/Retry ve mevcut ses yolu kanıtı) ses çıkışı açık yeni izole TV oturumunda kontrol ediyor. Önceki APK bekleme ifadeleri onay öncesindeki tarihsel durumu anlatır; gerçek fiziksel cihaz veya duyulan ses için henüz PASS yok.

**2026-10-30:** Kullanıcı birikmiş kontroller için Test ve PO ajanlarını yeniden yetkilendirdi; APK üretmeme talimatı sürüyor. Bağımsız **QA-003 zorunlu yeniden çalıştırmada güncel derlemeyi, 40/40 testi ve lint'i (0 hata/38 uyarı) geçti**. Önceki QA-001 erişim engeli normal Windows SDK/önbellek erişimiyle aşıldı. QA-002'deki eski tek düğmeli odak beklentisi, gözlenen Archive odağına göre iki düğmeyi de kesin olarak doğrulayan teste dönüştürüldü; üretim odağı değiştirilmedi. `app:tint` düzeltildi; kaynak/sorgu/oynatıcı UI için 12 test eklendi. Küçük Archive arama ve metadata örnekleri HTTP200 döndü; bunlar uygulama içi oynatma kanıtı değil.

Gerçek PO oturumu `/root/resumed_acceptance_po`, **yerel kontrol kapısını kabul etti, tam ürün kabulünü BLOCKED bıraktı**. Güncel uygulamada native video/ses/seek, gerçek TV girişleri, aktif oynatma kontrol zamanlaması, ağ/hata/iptal/yaşam döngüsü ve cihaz görünümü bekliyor. Toplam yeni QA oturumu **3**, Developer düzeltme turu **1**, PO incelemesi **1**. Tam kapsamın geçtiği iddia edilmez; güncel test APK'sı hazırlayıp TV emülatöründe devam etmek için önceki APK kısıtının kullanıcı tarafından kaldırılması gerekiyor.

Bağlı API 35 emülatöründe normal UI modu (`0x11`) gözlendi; kurulu uygulamanın kaynak sürümü doğrulanmadı. Mevcut `Television_720p_API_30` AVD'si ayrıca listelendi ama başlatılmadı. Bu kurulum güncel TV/oynatma doğrulaması olarak kullanılmadı. Yerel JVM/Robolectric kontrolleri, gerçek cihaz ve native video testlerinin yerine geçmez. Bu turda APK üretilmedi veya yüklenmedi.

Tamamlanan işler, ilk commit (`20110e6`), tarihsel kanıtların sınırları ve kontrol senaryoları [VALIDATION_BACKLOG.md](VALIDATION_BACKLOG.md) içinde kayıtlıdır. Aşağıdaki geliştirme bölümlerindeki "test yapılmadı" ifadeleri o geliştirme anının tarihsel kaydıdır; güncel doğrulama durumu bu üst bölüm ve takip dosyasından okunmalıdır. Gerçek cihaz/oynatma kanıtı birim testlerden ayrı tutulur.

## FULLSCREEN-001 — TV oynatma alanı ve görüntü oranı

**2026-10-30, kaynak uygulaması tamamlandı; doğrulama bekliyor:** Kullanıcı TV'de filmi açınca video geniş olmasına rağmen kenarlarda siyah bant gördüğünü bildirdi. Bu kullanıcı gözlemidir; cihaz/API, kullanılan uygulama sürümü ve filmin oranı kaydedilmedi. Analyst `/root/fullscreen_analyst` mevcut Archive oynatıcısının 40dp TV boşluğu, kalıcı başlık/durum satırları ve sürekli açık kontrollerini saptadı. Boşluk ve satırlar video alanını küçültür; kontroller de görüntüyü örter. Film/ekran oranı farkı ayrıca doğal siyah bant oluşturabilir; kullanıcının gördüğü bantların kesin nedeni cihaz/film üzerinde doğrulanmadı.

Video yüzeyi tüm pencereye yayıldı; dış boşluk ve sistem çubuğu güvenli alanları yalnızca üst kontroller/native kontrol katmanına uygulanıyor. Başlık, Geri, görüntü oranı ve durum/hata alanları video üstünde; aktif oynatmada kontroller beş saniyelik Media3 zaman aşımıyla gizlenebiliyor. Üst kontrol gizlendiğinde odak PlayerView'a veriliyor; native kumanda/dokunma akışı kontrolleri yeniden açıyor. Kumandayla üst kontrollerde işlem yapılması zaman aşımını yeniliyor; hata/yükleme durumları görünür tutuluyor ve kullanılabilir Retry odağı alıyor. Pencere sistem çubukları yalnızca bu etkinlik için gizleniyor, pencere odağı geri gelince tekrar uygulanıyor; global tema/manifest değiştirilmedi.

Varsayılan **oranı koru (FIT)** tüm görüntüyü gösterir. İsteğe bağlı **Ekranı doldur (ZOOM)** oranı koruyarak kenarları kırpar; **Oranı koru** ile geri dönülür. Üst kontrolde kırpma açıklaması var; seçim Bundle içinde yeniden oluşturma için saklanıyor. Dosyanın kendi içine işlenmiş siyah bantların otomatik tespiti/kaldırılması bu kapsamda değil.

Developer `/root/fullscreen_developer`, projedeki Media3 1.2.1 ve Core 1.12.0 kaynaklarından gerekli API'leri statik olarak kontrol edip yalnızca `app/src/main/java/com/yourname/app/ui/archive/ArchivePlayerActivity.kt`, `app/src/main/res/layout/activity_archive_player.xml`, `app/src/main/res/values/archive_strings.xml` dosyalarını değiştirdi. Önceki arama string'leri ve oynatıcının temel çözümleme/konum/kaynak bırakma akışı korundu. Eski URL oynatıcı, manifesto, tema ve bağımlılıklar bu düzeltmenin dışında kaldı.

Kaynak/diff/XML ve whitespace kontrolü yapıldı; test/derleme/cihaz/oynatma denemesi ve APK üretimi yapılmadı. Yerel statik kayıt `.gradle/fullscreen001-evidence/` içinde; Git tarafından dışlanır. Ertelenen senaryolar [VALIDATION_BACKLOG.md](VALIDATION_BACKLOG.md) içindeki **FULLSCREEN-01–05** maddelerinde tutuluyor; QA turu **0**, PO **askıda**. Derlenme, gerçek TV odak/tuş akışı ve sistem çubuklarına dönüş henüz doğrulanmadı.

Manuel deneme yolu: güncel kaynak sürümünde **Archive → film → Oynat → kontrolleri göster → Ekranı doldur**. Görüntünün kenardan kırpılmasını ve **Oranı koru** ile geri dönmesini; Geri, Retry, arka plan/dönüş ve ekran yeniden oluşturma davranışını kontrol edin. FIT modundaki doğal bantlar tek başına hata kabul edilmez.

## SEARCH-001 — Internet Archive film başlığı araması

**2026-10-30, kaynak uygulaması tamamlandı; doğrulama bekliyor:** Kullanıcı sıradaki adım olarak Archive kataloğunda aramayı seçti. Analyst `/root/archive_search_analyst` kapsamı inceledi; Developer `/root/archive_search_developer` uygulanabilirliği değerlendirip kodu ekledi. Mevcut Archive ekranına **Film başlığında ara** alanı, **Ara** düğmesi ve açıklamalı **Temizle (×)** simgesi eklendi. Gönderim kullanıcı eylemiyle yapılıyor; her harfte istek yok. Cihaz/klavye üzerindeki davranış henüz gözlenmedi.

Başlık en fazla 160 karakter; boşluk/kontrol karakterleri normalize ediliyor. Sabit film/koleksiyon/lisans koşullarına, ters eğik çizgi ve çift tırnakları kaçırılmış literal başlık ifadesi ekleniyor; URL kodlamasını mevcut `Uri.Builder` yapıyor. Çok sözcüklü giriş bir başlık ifadesidir; yazım hatası düzeltme veya kelimenin herhangi bir parçasını bulma vaadi yoktur. Archive'ın [resmî arama açıklaması](https://archive.org/advancedsearch.php) ve bağlantı verdiği [Lucene sorgu sözdizimi](https://lucene.apache.org/core/3_6_2/queryparsersyntax.html) yalnızca belge olarak incelendi; canlı arama isteği veya oynatma denemesi yapılmadı.

Yazılan taslak ile gönderilmiş sorgu ayrı tutuluyor; sonuçların hangi başlık ifadesine ait olduğu alanın altında gösteriliyor. Farklı sorgu eski isteği geçersiz kılıp iptal ediyor, liste ve sayfalama baştan başlıyor; `Retry-After` beklemesi korunuyor. Aynı sorguyu tekrar göndermek listeyi sıfırlamıyor; hata için **Yeniden dene** kullanılıyor. Boş giriş/Temizle genel kataloğa dönüyor. Sorgu başına mevcut 20 kayıt/sayfa, 5 sayfa sınırı ve kimlikle tekrar ayıklama korunuyor.

Sonuçlar, uygulanmış sorgu, taslak, metin seçimi, hata, odak ve grid aynı Bundle içinde saklanıyor. İlk sayfa isteği sırasında yeniden oluşturmada uygulanmış sorgu yeniden yüklenebiliyor; yüklenmiş sayfalar korunuyor, sonraki sayfa için **Daha fazla yükle** kullanılabiliyor. Yeni sorgular eski yanıtlarla karışmaması için nesil kontrolünden geçiyor. Bu davranışlar henüz çalıştırılarak doğrulanmadı.

Değişen uygulama dosyaları: `app/src/main/java/com/yourname/app/data/archive/ArchiveRepository.kt`, `app/src/main/java/com/yourname/app/ui/archive/ArchiveCatalogActivity.kt`, `app/src/main/res/layout/activity_archive_catalog.xml`, `app/src/main/res/values/archive_strings.xml`. Yeni bağımlılık, manifest, veritabanı veya oynatıcı değişikliği yok. Önceki kaynak erişimi kodu, kullanıcı ajan ayarları ve bilinçli `.opencode` silmeleri korundu. Geliştirici yalnızca kaynak/diff incelemesi, XML okuma ve whitespace kontrolü yaptı; bunlar uygulama testi veya derleme kanıtı değildir.

Manuel deneme yolu: **Ana Sayfa → Archive ekle/aç → başlık gir → Ara**. Örnek giriş: `Chaplin` (sonuç bulunacağı garanti edilmez). Arama sonucunu açıp Geri dönme, Daha fazla yükle, taslak metni göndermeden değiştirme, × ile genel kataloğa dönme ve hata sonrası Yeniden dene adımlarını kontrol edin. Önceki APK'nın güncel kaynak kodunu içerdiğini varsaymayın.

Ertelenen kapsam [VALIDATION_BACKLOG.md](VALIDATION_BACKLOG.md) içindeki **SEARCH-01–06** senaryolarında kayıtlı. Test/derleme/lint/cihaz/ağ denemesi ve APK üretimi askıda; QA turu **0**, PO **askıda**.

## SOURCE-HOME-001 — ana ekrandan kaynak erişimi

Kullanıcı bu adım için **ana ekrandan kaynak erişimini** seçti. Gerçek Analyst (`/root/blueprint_analyst`) ve Developer (`/root/catalog_developer`) oturumlarıyla tasarım ve uygulanabilirlik incelemesi yapıldı. Mevcut ana ekranın ortak başlığına **Archive ekle / Archive aç** eylemi eklendi; önceki **URL ile oynat** girişi aynı satırda korunuyor. Kaydedilmiş geçerli kaynak varsa açma etiketi gösteriliyor. İki durumda da yalnızca desteklenen canonical kaynak kaydedilip mevcut Archive kataloğu açılıyor; etiket bağlantının veya oynatmanın doğrulandığını ifade etmiyor. Bu davranış kaynak kodunda tamamlandı, cihaz üzerinde gözlenmedi.

`SavedArchiveSourceStore`, mevcut `archive_source` / `last_source` kaydını Home ve Main arasında paylaşıyor. Geçerli eski kayıtları canonical adrese dönüştürerek okuyor; geçersiz/yanlış türde veya 2048 karakteri aşan değerleri kullanmıyor. Okuma sırasında kaydı değiştirmiyor. Home açılışı/dönüşü yerel kayda göre etiketi ve düğmenin kullanılabilirliğini güncelliyor; ağ isteği, otomatik katalog açma veya demo listeyi yeniden kurma başlatmıyor.

Kaynak eylemi bölümün odak hedefine katıldı; geçiş sırasında tekrar basışlar engelleniyor, bekleyen yerleşim işlemi son odak hedefini okuyor. Dokunmada mantıksal dönüş hedefi saklanıyor, kumandada görsel odak geri isteniyor. Standart Android dokunma akışında ilk basışı yalnızca odak alma için tüketme riski nedeniyle `focusableInTouchMode=false` kullanıldı; özel dokunma olayı müdahalesi eklenmedi. Sonraki kart/URL eylemleri kendi odak hedefini kaydediyor.

Değişen uygulama dosyaları: `data/archive/SavedArchiveSourceStore.kt` (yeni), `ui/catalog/CatalogHomeActivity.kt`, `ui/MainActivity.kt`, `res/layout/catalog_home_content.xml`, `res/values/catalog_strings.xml`. İlk üç yol `app/src/main/java/com/yourname/app/`, kaynak dosyaları `app/src/main/` altındadır. Manifest, bağımlılıklar, sağlayıcı/oynatıcı/scraper/Room ve test dosyaları değiştirilmedi. Dört mevcut uygulama dosyası değişti, bir dosya eklendi; geliştiricinin snapshot'ındaki diğer 64 uygulama/konfigürasyon dosyası aynı kaldı.

**Durum: kaynak uygulaması tamamlandı; doğrulama bekliyor.** Test, derleme, lint, cihaz/ağ denemesi, Test/PO ajanı ve APK üretimi yapılmadı. QA turu: **0**; PO: **askıda**. Derlenme, tek dokunuş, dar ekran/büyük yazı yerleşimi, geri dönüş ve yeniden oluşturma henüz çalıştırılarak doğrulanmadı. Sonraki turda [VALIDATION_BACKLOG.md](VALIDATION_BACKLOG.md) içindeki **HOME-SRC-01–06** senaryoları kullanılacak. Yerel statik handoff/koruma kaydı `.gradle/source-home001-evidence/` altındadır; bu klasör Git tarafından dışlanır.

Manuel deneme yolu: güncel kaynak sürümünde **Ana Sayfa → Archive ekle/aç → film kataloğu**. Geri dönüp aynı bölümü/liste konumunu kontrol edin; **URL ile oynat** ekranını yeni açtığınızda kaynak adresi dolmalıdır. Hiç kaynak kaydedilmemiş durum, önceden kaydedilmiş durum, telefon/tablet dokunması ve TV kumandası ayrıca denenmelidir. Bu adımlar henüz çalıştırılmış sonuçlar değildir.

## ARCHIVE-001 — gerçek kaynak akışı, henüz derlenmedi/çalıştırılmadı

Mevcut **Ana Sayfa → URL ile oynat** alanı, desteklenen Internet Archive adreslerini önce tanır ve ayrı gerçek kaynak ekranını açar. `https://archive.org/details/feature_films`, Archive kök adresi ve bilinen hostların şemasız biçimi desteklenir. Bilinen HTTP/default port biçimleri sabit HTTPS kaynak adresine dönüştürülür; kullanıcı bilgisi, benzer görünümlü host, farklı port, diğer Archive yolları, query/fragment kabul edilmez. Diğer siteler önceki Jsoup/WebView akışına gider. Yeni gönderimlerde eski çözümleme geri çağrılarının arkada oynatma başlatmasını engelleyen istek nesli kontrolü vardır. Archive'a geçiş eski oynatıcıyı duraklatır ve eski bekleme durumunu temizler.

Tanınan son kaynak URL'si yalnızca canonical Archive adresi olarak `SharedPreferences` içinde tutulur ve yeni açılan URL alanına yazılır. Film dosyası adresi, kullanıcı bilgisi, kimlik doğrulama veya geçici medya bilgisi kalıcı olarak saklanmaz. Home/NAV, kurgusal demo repository/Details, mevcut oynatıcı/scraper/Room kaynakları değiştirilmedi.

Yeni `data/archive/` kaynakları (`ArchiveSource`, `ArchiveModels`, `ArchiveRepository`) yalnızca resmi HTTPS JSON uçlarını kullanır: `advancedsearch.php` ve `metadata/{identifier}`. Arama `collection:feature_films AND mediatype:movies AND licenseurl:*` ile **yalnızca filmleri** getirir; dizi/sezon/bölüm üretilmez. Sayfa başına **20 kayıt**, en çok **5 sayfa/100 satır** alınır, kimlikle tekrarlar ayıklanır. Sabit sıralama `downloads desc`, ardından `identifier asc`; kaynak verisi değişebildiği için sayfalar bir snapshot garantisi değildir. Kart görselleri yerel genel placeholder'dır; uzak poster indirme veya image-loader eklenmedi.

JSON istemcisi `Dispatchers.IO`, `HttpURLConnection` ve mevcut Jsoup ile metadata HTML temizliği kullanır. Bağlantı/okuma zaman aşımı 10'ar saniye; okuma döngüsünde toplam süre sınırı 25 saniye, arama gövdesi 512KiB ve metadata gövdesi 4MiB ile sınırlı. API yönlendirmeleri takip edilmez. İptalde bağlantı kapatılır, nesil kontrolleri geç yanıtları reddeder, bağlantılar finally içinde bırakılır. Erişim/ağ/zaman aşımı/parse/kullanılamaz/istek sınırı durumları ayrılır. Otomatik sonsuz retry yoktur; sayfa hatasında önceden yüklenen kartlar korunur. Katalog yükleniyor/içerik/boş/hata+Yeniden dene durumları gösterir; kimlik, sınırlı başlık/tarih listesi, sayfa ve grid durumu yeniden oluşturma için saklanır. Normal Details/Player dönüşünde katalog tekrar yüklenmez.

Yeni `ui/archive/ArchiveCatalogActivity`, `ArchiveDetailsActivity`, `ArchivePlayerActivity`, `ArchiveCatalogAdapter` ve küçük UI hata eşlemesi ayrı akışı oluşturur. Manifest yalnızca bu üç iç etkinliği kaydeder; SDK/izin/paket/Gradle değişmedi. Ayrıntı, kimlikten güncel metadata alır; gerçek başlık/tarih/açıklama/süre/lisans bilgisi gösterir. Kısıtlı/özel kayıt, koleksiyondan çıkmış kayıt veya erişilebilir MP4 bulunmaması açıkça belirtilir ve Oynat gösterilmez. Her katalog kaydının oynatılabilir olduğu varsayılmaz.

Oynat, yalnızca Archive kimliğini native player'a taşır. Player yeniden metadata alarak public MP4 dosyası seçer, güvenli/encoded `download/{id}/{file}` adresi ve `video/mp4` içeren geçici `PlaybackDescriptor` üretir. Dosya adında yol ayırıcı/kontrol karakteri kabul edilmez. Medya konumu metadata kartına veya kalıcı depoya yazılmaz. Mevcut Media3 ile ayrı ExoPlayer ve standart PlayerView dokunma/D-pad/seek kontrolleri kullanılır; Geri, durum ve manuel Retry görünürdür. Hazır/buffering/gerçek oynatma/hata ayrı bildirilir; network/timeout/erişim/dosya/format hataları sade mesajlara eşlenir. Konum/playWhenReady saklanır; onStop/onDestroy çözümlemeyi iptal eder ve player'ı bırakır. Hızlı Oynat dokunuşlarına karşı düğme dönüşe kadar kilitlenir. Eski ExoPlayerManager ve VideoPlayerActivity/PiP davranışı değiştirilmedi.

**Bu aşamada kullanıcı talimatıyla test, Gradle/build/lint, ağ/cihaz/emülatör denemesi, QA/PO ve APK üretimi yapılmadı; test dosyaları değiştirilmedi.** Yalnızca statik kaynak/kaynak dosyası incelemesi ve koruma hash'leri vardır. Önceki `.gradle/archive-source001-evidence/QA-001-report.md` içindeki HTTP 200 JSON ve 302→206 MP4 gözlemleri sağlayıcı araştırmasıdır, uygulama doğrulaması değildir. Derlenme, API entegrasyonu, gerçek decode/seek, yaşam döngüsü ve üç cihazdaki görünüm/giriş henüz doğrulanmadı. `.gradle/archive001-evidence/` ilk kaynak snapshot'ını, düzenlenen özgün kopyaları ve handoff kaydını tutar.

### Kullanıcının manuel denemesi

1. **Manuel denemede güncel kaynak sürümünden ürettiğiniz uygulamayı kullanın.** CATALOG-001 aşamasındaki tarihsel APK, NAV/Archive değişikliklerini içermez. Daha sonra yerelde farklı hash'e sahip bir APK gözlendi; hangi kaynak sürümünü içerdiği doğrulanmadı. APK'nın varlığı tek başına güncel kodun test edildiğini göstermez. Ajanlar bu geliştirmelerde yeni APK üretmedi.
2. Ana Sayfa'da **URL ile oynat** ekranını açın. Mevcut alana `https://archive.org/details/feature_films` yazın ve **Kaynağı aç / URL’yi çözümle** düğmesine basın. Gerçek Internet Archive/Feature Films başlığını ve çevrimiçi film kartlarını bekleyin.
3. **Daha fazla yükle** ile sonraki sayfayı alın. Bir kartı açıp Geri dönün; yüklenmiş kartların/konumun korunmasını kontrol edin. En çok 5 sayfa/100 satır sınırı ve yerel placeholder görseller beklenen kapsamdır.
4. Film ayrıntısında güncel künyeyi kontrol edin. Kullanılabilir MP4 varsa **Oynat** ile native player'ı açın; pause/play, ileri/geri seek ve Geri → Details → katalog dönüşünü deneyin. Listede yer alırsa **Sex Madness (`sex_madness`)**, önceki sağlayıcı araştırmasında MP4 görülen bir örnektir; uygulamaya sabitlenmedi ve güncel kullanılabilirliği garanti edilmez.
5. MP4'siz/kısıtlı kayıtta açık mesaj ve gizli Oynat bekleyin. Katalogda görünmesi tek başına oynatma vaadi değildir. Offline/ağ hatasında Yeniden dene mesajını, sonraki sayfa hatasında eski kartların korunmasını kontrol edin; tekrar bağlanınca manuel Retry kullanın.
6. URL ekranını yeniden açtığınızda son tanınan kaynak adresinin dolmasını, diğer site URL'lerinin önceki akışa gitmesini ve kurgusal demo gezinmesinin korunmasını kontrol edin. Telefon/tablet/TV üzerinde D-pad/OK, dokunma, load-more, Back ve player kontrollerini; döndürme/arka plana alma sonrası konum davranışını ayrıca deneyin.

## NAV-001 — önceki kaynak değişikliği, çalıştırma askıda

NAV-001, mevcut katalog etkinliğine üç gerçek hedef ekler: **Ana Sayfa** tüm 12 kaydı, **Filmler** yalnızca 6 `MOVIE` kaydını, **Diziler** yalnızca 6 `SERIES` kaydını gösterir. Aynı yerel repository, adapter ve yalnızca String kimlik taşıyan Details sözleşmesi kullanılır. Bölüm değişimi yalnızca dokunma/OK etkinleştirmesiyle yapılır; navigasyon öğesinin odak alması veya etkin hedefe yeniden basılması listeyi sıfırlamaz.

Compact pencerede alt gezinme, `w600dp` dokunmatik pencerede navigation rail, `television` UI modunda yan D-pad menüsü tanımlandı. `layout-w600dp-television` birleşik varyantı genişlik önceliğinin TV menüsünü geçersiz kılmasını önler. TV seçimi yalnızca genişliğe dayanmaz. Aynı include/nav kimlikleri ve view türleri bütün varyantlarda korunur; ortak içerik `res/layout/catalog_home_content.xml` içindedir. TV menüsünün dış kenarları 40dp güvenli boşluk bırakır. Seçili hedef kırmızı zemin/çerçeveyle, kumanda odağı ayrı beyaz çerçeveyle gösterilir; gezinme hedefleri en az 48dp'dir.

Her bölüm kendi sabit seçili kimliğini, liste durumunu, pencere genişliğini/sütun sayısını ve grid/URL/navigasyon odak hedefini saklar. Aynı geometride kayıtlı yerleşim/ofset, genişlik değişiminde mantıksal kart seçimi geri yüklenir. Hızlı bölüm değişimlerinde henüz yerleşmemiş listenin başka bölümün kaydını ezmemesi için yakalama ve ertelenmiş odak işlemleri sınırlandı. Kategoride sistem Geri, Ana Sayfa'ya döner; Details dönüşü mevcut etkinlik üzerinden çıkılan kategoriyi korur. Boş kategori metni, diğer bölüm hedefleri ve URL ekranı erişimi bulunur.

Kaynaklar: `ui/catalog/CatalogHomeActivity.kt`, yeni `CatalogSection.kt`, Home içerik/uyarlanabilir yerleşimleri ve yalnızca gezinmeye ait string/style/renk/vektör kaynakları. `CatalogAdapter`, domain/repository örnekleri, Details, manifest, Gradle, yerel SDK ayarı, eski oynatıcı/scraper/Room kodu ve mevcut testler değiştirilmedi.

**Kullanıcı talimatıyla NAV-001 için testler, Gradle/build/lint, cihaz/emülatör kontrolleri, QA/PO ve APK üretimi çalıştırılmadı; test dosyaları da değiştirilmedi.** Yalnızca statik kaynak/XML incelemesi ve koruma hash'leri kullanıldı. Bu nedenle derlenme, yeni gezinme akışlarının çalışma zamanı, odak/ofset ve cihaz görünümü henüz doğrulanmış değildir. `.gradle/nav001-evidence/` ilk snapshot'ı, özgün düzenlenen dosyaları ve statik koruma kayıtlarını tutar. Aşağıdaki sonuçlar **NAV-001 öncesindeki CATALOG-001 aşamasına ait tarihsel kanıttır; güncel NAV kodunu doğrulamaz.**

## CATALOG-001 — NAV öncesi kayıt

CATALOG-001, mevcut `:app` modülüne **FilmHub çevrimdışı demo kataloğu → içerik ayrıntıları** akışını ekler. 12 kurgusal film/dizi ve türe göre yerel vektör görseller kullanılır. Katalog veri modeli oynatma adresi veya Android kaynak kimliği içermez. Katalog ekranları ağ, oynatıcı veya veritabanı başlatmaz.

Geliştirici ön kontrolünde **28/28 test geçti; debug APK derlendi; lint 0 hata ve öncekiyle aynı 36 uyarı bildirdi**. Bağımsız QA ve PO kabulü bu geliştirici kaydının dışındadır. Cihaz/emülatör görsel testi veya gerçek oynatma testi yapılmadı; APK kurulmadı ve yayınlanmadı.

## Dosyalar ve sorumluluklar

```text
app/src/main/java/com/yourname/app/
├── data/catalog/
│   ├── CatalogItem.kt                 # Saf metadata, sabit String kimliği ve film/dizi türü
│   ├── CatalogRepository.kt           # Listeleme ve kimlikle bulma sözleşmesi
│   └── LocalDemoCatalogRepository.kt  # Değiştirilemeyen, yerel 12 örnek
├── data/model/MediaModels.kt          # Mevcut oynatma/sezon/bölüm modelleri
├── database/                          # Mevcut Room kaynakları
├── player/                            # Mevcut Media3 oynatıcı
├── scraper/                           # Mevcut Jsoup/WebView çözümleyicileri
└── ui/
    ├── catalog/
    │   ├── CatalogHomeActivity.kt      # Ana Sayfa/Filmler/Diziler, bölüm durumu ve gezinme
    │   ├── CatalogDetailsActivity.kt   # Kimlikle metadata, bulunamadı durumu ve Geri
    │   ├── CatalogAdapter.kt           # Dokunma/D-pad kartları ve yerel görsel eşlemesi
│   └── CatalogSection.kt           # Bölüm filtreleri ve bölüm başına UI durumu
    ├── MainActivity.kt                # Korunan URL girişi ve oynatma akışı
    ├── VideoPlayerActivity.kt         # Korunan ayrı oynatıcı/PiP ekranı
    ├── adapter/EpisodeAdapter.kt
    └── bottomsheet/EpisodeBottomSheet.kt
```

Yeni XML kaynakları:

- `res/layout/activity_catalog_home.xml`, `activity_catalog_details.xml`, `item_catalog.xml`.
- `layout-w600dp/`, `layout-television/`, `layout-w600dp-television/` içinde aynı binding kimliklerini taşıyan yatay ayrıntı yerleşimleri.
- `values/catalog_strings.xml` ve temel/geniş/TV/birleşik TV boyut kaynakları. Ana katalog sütunları sırasıyla 2/4/5; genişlik ile TV birlikte eşleştiğinde TV kaynakları korunur.
- `drawable/catalog_movie_art.xml`, `catalog_series_art.xml`, `catalog_card_background.xml`, `catalog_tv_banner.xml`. Ağdan poster alınmaz; TV banner vektörü 16:9 oranındadır.

`AndroidManifest.xml` normal ve Leanback başlatıcılarını `ui.catalog.CatalogHomeActivity` üzerine taşır. Leanback ve dokunmatik ekran özellikleri isteğe bağlıdır. Ayrıntı etkinliği dışa kapalıdır. `MainActivity` açıkça “URL ile oynat” düğmesiyle erişilebilir; mevcut `VideoPlayerActivity` ve PiP bildirimi korunur. Uygulama etiketi `StreamApp`, kimliği `com.yourname.app`, izinler ve cleartext ayarı değişmedi.

`Home → Details` intent'i yalnızca sabit String içerik kimliğini taşır; ayrıntı ekranı aynı yerel depodan metadata bulur. Eksik, boş veya bilinmeyen kimlikte okunabilir mesaj ve çalışan Geri düğmesi vardır. Boş katalogda URL ekranı erişilebilir kalır. Ayrıntılarda oynatma, bölüm seçimi, arama, ayarlar veya favori düğmesi yoktur.

Kartlarda görünür odak çerçevesi ve en az 48dp dokunma hedefi bulunur. Ana ekran, kimlik ve liste yerleşim durumunu birlikte saklar: aynı genişlikte liste konumu/ofseti, değişen genişlikte seçilen mantıksal içerik geri yüklenir. Üst URL düğmesinin odağı da korunur. Normal Geri akışı mevcut etkinlik yığınını kullanır; `onResume` içinde liste sıfırlanmaz.

## Araç zinciri ve bağımlılıklar

Gradle wrapper **8.2.1**, AGP **8.2.2**, Kotlin **1.9.22**, KSP **1.9.22-1.0.17**, `compileSdk/targetSdk = 34`, `minSdk = 24` ve Java/Kotlin hedefi **1.8** korundu. Gerçek ön kontroller Microsoft OpenJDK **17.0.9** ve mevcut Android SDK ile çalıştırıldı. View Binding kullanılıyor.

`app/build.gradle.kts`, zaten transitif çözülen RecyclerView **1.3.0** için doğrudan bağımlılık ekler. Kaynaklı yerel Activity testleri için `unitTests.isIncludeAndroidResources = true` ve Robolectric **4.12.2** eklendi. JUnit **4.13.2** ve mevcut üretim kitaplık sürümleri korundu. Compose, Hilt, yeni modül, şema geçişi veya yeni izin eklenmedi.

## Gerçek geliştirici ön kontrolü

Komutlar proje kökünde, yalnızca işlem için doğru `ANDROID_HOME` ile ve mevcut `gradlew.bat` kullanılarak çalıştırıldı. Ortak seçenekler: `--offline --no-daemon --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2048m --console=plain`. SDK ve önbellek erişimi sandbox dışı dar izinle yapıldı; global ayar/kurulum/dependency yükseltmesi yapılmadı.

| Komut | Gözlenen sonuç |
| --- | --- |
| `gradlew.bat :app:tasks --all` | Offline görev keşfi SDK/önbellek erişimiyle başarılı. İlk sandbox denemesi AGP önbelleğine erişemedi. |
| İlk `:app:testDebugUnitTest :app:assembleDebug :app:lintDebug --continue` | 28 testten 3 odak gözlemi başarısız; assembly başarılı, lint 0 hata/48 uyarı. |
| Düzeltilmiş `:app:testDebugUnitTest --tests '*CatalogActivitiesTest'` | 12/12 Activity testi geçti. |
| Son `:app:testDebugUnitTest :app:assembleDebug :app:lintDebug --continue` | **BUILD SUCCESSFUL**, 28 test, 0 başarısızlık/hata/atlanan; assembly başarılı; lint **0 hata/36 uyarı**. |

Test dağılımı:

- `LocalDemoCatalogRepositoryTest`: 5 test; kimlik benzersizliği, türler/metadata, sıra/başlıktan bağımsız lookup, bilinmeyen kimlik, değiştirilemeyen örnekler.
- `CatalogActivitiesTest`: 12 test; gerçek Activity/ViewBinding kaynakları, film+dizi dokunma geçişi, geçersiz kimlikler/Geri, boş katalog, D-pad/OK ve görünür odak, standart/TV başlatıcı, 360×800dp/800×1280dp/960×540dp TV kaynakları, kaydırılmış seçim/Geri/yeniden oluşturma, genişlik değişimi ve üst düğme odağı.
- Korunan `ContentScraperTest`: 11 deterministik HTML ayrıştırma testi.

İlk üç null-odak bulgusunun nedeni Robolectric 4.12.2 `ShadowActivity.getCurrentFocus()` yönteminin gerçek görünüm odağı yerine ayrı bir gölge alanı döndürmesiydi. Testler aynı seçim/ofset beklentilerini gerçek `window.decorView.findFocus()` üzerinden doğrular. Pencere odağı ve D-pad olayları framework giriş aşamalarına iletilir; üretim odağına özel bir test geçirme çözümü eklenmedi. Dokunma kontrolü gerçek `MotionEvent` aşağı/yukarı olayları kullanır. Test bastırma veya gevşetilmiş beklenti eklenmedi.

Kataloğun eklediği 12 lint uyarısı; API 24 uyumlu `ViewCompat` erişilebilirlik başlıkları, RTL padding çiftleri, çoğul kaynaklar ve daha küçük vektör banner boyutuyla giderildi. Son lint bulguları önceki raporla kimlik/önem/mesaj/dosya bakımından aynı: `HardcodedText` 14, `GradleDependency` 11, `Overdraw` 4, `SetTextI18n` 4, `Autofill` 1, `OldTargetApi` 1, `TextFields` 1. Baseline, suppression veya hata gizleyen Gradle ayarı eklenmedi. SDK XML sürüm uyarısı gözlendi; görevleri durdurmadı.

NAV-001 öncesi CATALOG-001 aşamasında `app/build/outputs/apk/debug/app-debug.apk` yoluna üretilmiş tarihsel APK, **NAV-001 ve ARCHIVE-001 değişikliklerini içermez**. Bu kayıt, aynı yolda daha sonra bulunan farklı APK'nın içeriğini tanımlamaz. Tarihsel SHA-256:

```text
E413B8CF3665ACCDDE3600A371F08A9C4D7C03F8A41EFCD090E02A182B7D67C1
```

## Koruma ve kalan doğrulama

CATALOG-001 yalnızca yeni katalog kaynaklarını/testlerini ve önceden var olan üç dosyayı (`app/build.gradle.kts`, manifest, bu belge) değiştirir. Orkestratörün 58 dosyalık ilk snapshot'ında bu üç dosya ve kaynağı doğrulanamayan eşzamanlı `.idea/workspace.xml` değişikliği ayrıldığında kalan **54 özgün dosyanın hash'i aynıdır**. IDE değişikliği geri alınmadı. `local.properties`, eski Activity kaynakları/yerleşimleri, oynatıcı, scraper, Room, 11 parser testi ve ajan talimatları korundu.

Görev keşfi, ilk başarısızlıklar, odak kök nedeni, son JUnit XML/lint raporları ve koruma kayıtları Git tarafından dışlanan `.gradle/catalog001-evidence/` altındadır. Önceki BUILD-001 ve TEST-001 kayıtları kendi kanıt klasörlerinde kalır.

Kullanıcının güncel talimatıyla yeni test/QA/PO ve derleme/APK işlemleri tekrar istenene kadar askıdadır. Fiziksel cihaz/emülatör görselleri, gerçek kumanda hissi, gerçek ağ/oynatma, PiP, Room entegrasyonu ve release/imzalama bu paket kapsamında çalıştırılmadı. Bağlı cihaz yoktu; emülatör başlatılmadı. Bu sürüm yerel debug prototipidir, mağaza yayını doğrulaması değildir.
