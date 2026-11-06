# Proje yapısı ve doğrulama kaydı

## Güncel çalışma kararı ve ertelenen doğrulamalar

**TV referans uyumu / His Girl Friday (06.11.2026):** Yinelenen özet yerine aynı yerde açılır tek özet; görünür arka plan/yerel metin karartması;44spTVbaşlık; gerçek ikonlu uyarlanabilir eylemler ve tür chip'leri eklendi. TV ana sayfa/detay menüsü176dp yazılı/ikonlu sol çubuk, kırmızı seçili işareti,7mevcut hedef ve altta Ayarlar kullanır. Kaynak satırı ilerlemeden sonra görünür: güncel kanıt varsa oynatılabilir, yalnız metadata varsa video bulundu der; kanıt süresi/kaynak değişimi yazıyı düşürür, oynatmayı değiştirmez. Developer9 sınıf/65 hedefli test geçti. Kök oturum960×540HisGirl1940test önizlemesini görsel inceledi; görsel/veriler sentetiktir, gerçek API/TV kanıtı değildir. QA/PO askıda, APK/commit yok; gerçek His Girl Friday metadata/kapak ve TV/kumanda kontrolü ertelendi.

**Ayarlar simgesi sol menünün altında (06.11.2026):** TV/tablet sol çubuğunda24dp dişli,48dp erişilebilir hedefle en alta sabitlendi; üstteki5menü kısa ekranda kayabilir. Sol çubuk varken başlıktaki Ayarlar gizlenir; dar telefonda tek başlık simgesi korunur, alt menü değişmez. Arama↔Ayarlar kumanda bağlantıları ve geri dönüş odağı korunur. Developer3 sınıf/16 hedefli test ilk koşuda geçti; gerçek TV görüntüsü/kumanda kontrolü ertelendi. QA/PO askıda, APK/commit yok.

**Atıf Ayarlar'a taşındı (06.11.2026):** Ana sayfa üstündeki48dp dişli simgesi, dışarıya kapalı SettingsActivity ekranını açar. Hakkında -> Veri kaynakları bölümünde resmî TMDB logosu, zorunlu açıklama ve site bağlantısı her zaman bulunur. Detay ekranından atıf kaldırıldı; puan/tür/oyuncu alanları korundu. Alt detay görünürlüğü gerçek oyuncu/lisans/tam özete bağlandı. Son6 Ayarlar/gezinme testi ve önceki koşudan değişmeyen47 kontrol geçti (53 farklı kontrol, tek koşu değil). QA/PO askıda; gerçek TV/kumanda/tarayıcı doğrulaması ertelendi, APK/commit yok.

**TMDB film bilgileri (06.11.2026):** `data/tmdb` istemci/depo/model ve ArchiveDetails isteğe bağlı zenginleştirmesi eklendi. Git dışı local.properties alanları BuildConfig'e aktarılır; okuma jetonu önceliklidir. Kesin başlık+yıl eşleşmesi ve ayrıntı tekrar doğrulaması sonrası TMDB puanı/oy sayısı, türler, oyuncu/yönetmen, özet ve sınırlı görseller gösterilir. Belirsiz/yılsız/hatalı sonuçta kaynak bilgileri korunur; oynatma/ilerleme/favori kimliği değişmez. Kaynak kapağı ile TMDB görselleri ayrı tutulur, eski yanıtlar uygulanmaz. Resmî logo ve Veri kaynakları atfı eklendi. Developer7 sınıf/52 hedefli test geçti; gerçek jeton/API ve TV görünümü henüz doğrulanmadı. QA/PO askıda; APK/commit yok. Dizi bilgileri, kalıcı TMDB önbelleği ve katalog kimlik birleştirmesi bu adımda eklenmedi.

**Sinematik film detayı (06.11.2026):** Onaylanan taslak ArchiveDetails ekranına uyarlandı: geniş ekranda solda dikey kapak, sağda başlık/tarih/süre/özet ve eylemler; dar ekranda alt alta düzen. Aynı sınırlı kapak görseli koyu geçişli arka planda tekrar kullanılır. Gerçek kayıtlı konum ve ilk video süresi biliniyorsa izleme çubuğu gösterilir; uzun özetin tamamı alt bölümde korunur. Büyük yazı/uzun metadata taşması ve gereksiz yeniden yerleşim isteği düzeltildi. C7 odak koruması, hata/Retry/favori/çevrimdışı davranışlar korunur. Puan/tür/oyuncu verisi kaynakta olmadığından uydurulmadı; TMDB entegrasyonu eklenmedi. Developer4 sınıf/36 test geçti; gerçek TV görünümü ve kumanda kontrolü ertelendi. QA/PO askıda, APK/commit yok.

**Yarı saydam oynatma menüsü (06.11.2026):** Ortadaki seçim pencereleri kaldırıldı. Ortak PlayerTrackControls alt düğmeye bağlı, koyu yarı saydam PopupWindow içinde kategori ve Media3 iz seçim satırlarını gösterir; video karartılmaz. Uzun liste kayar, beyaz seçili/odaklı satırlar48dp hedeflidir; seçim anında uygulanır, Geri önce kategorilere döner. Ekran/iz/oynatıcı güncellik korumaları ve kontrol gizleme süresi korunur. Developer3 sınıf/28 test geçti. Gerçek TV görünümü/kumanda Geri olayı henüz denenmedi; test Geri'nin kullandığı dismiss sözleşmesini doğrular. QA/PO askıda, APK/commit yok.

**Oynatıcı alt kontrolleri (06.11.2026):** Kullanıcının ekran görüntüsüne göre Ekranı doldur ve Oynatma seçenekleri, üst başlıktan Media3'ün yerleşik alt çubuğuna 48dp simgeler olarak taşındı. Dar alanda yerleşik taşma menüsü kullanılır; süre/ayarlar korunur. Üstte Geri/başlık/durum kalır, açıklamalar Türkçe erişilebilirlik metni/ipuçlarıyla verilir. Seçim penceresi açıkken otomatik gizleme durur, kapanınca süre geri yüklenir. Developer3 sınıf/25 hedefli test geçti; gerçek TV görünümü/kumanda kontrolü ertelendi. QA/PO askıda, APK/commit yok.

**Oynatıcı kalite/ses/altyazı seçimi (06.11.2026):** İki oynatma yolunda tek `Oynatma seçenekleri` düğmesi, ortak `player/PlayerTrackControls.kt` üzerinden Media3'ün mevcut iz seçim pencerelerini açar. Yalnızca desteklenen iz içeren kategoriler sunulur; Otomatik/Kapalı seçenekleri Türkçedir. Parametre değişimi konum veya oynatma durumunu değiştiren çağrı yapmaz; eski oynatıcı/iz/pencere seçimleri reddedilir, stop/PiP/iz değişiminde pencere kapanır. Normal arka plan dönüşünde seçimler korunur; Activity yeniden oluşturulursa varsayılana döner. Kalıcı tercih, dış altyazı veya kaynak değiştirme eklenmedi. Developer3 sınıf/22 hedefli test geçti; QA/PO askıda, gerçek TV seçim/odak ve akış geçişi kontrolleri ertelendi. APK/commit yapılmadı. Kullanıcı Tilvids'e özel favori/ilerleme önerisini atladı; odak film/dizi, spor ileride.

**Kaynak durum açıklamaları (06.11.2026):** `ui/SourceHealthText.kt` bilinen hata türlerini güvenli Türkçe açıklamalara çevirir. Ana sayfa kaynak rafında başarısız doğrulamalar, nedeni bilinmeyen sonuçlar, henüz denenmemiş içerikler ve süre sınırı ayrı anlatılır; doğrulanan kartlar ve Yeniden dene/Tümünü gör korunur. Başarılı yeniden deneme eski hata açıklamasını temizler. Kaynak yönetiminde analiz hatasının açıklaması gösterilir; tüm kaynağın çevrimiçi/çevrimdışı olduğu iddia edilmez. Ek ağ isteği, kalıcılık veya politika değişikliği yoktur. Developer5 sınıf/86 hedefli test geçti; QA/PO askıda, TV görünümü ve canlı hata geçişleri ertelendi. APK/commit yapılmadı.

**Archive detay bilgi düzeni (05.11.2026):** hazır/AVAILABLE durumdaki teknik başarı mesajı ve pasif favori okumasının tekrar metni gizlenir; eylem düğmelerinden sonra özet gelir. Yükleme, hata/uygunsuzluk, Retry ve kullanıcının açık kaydet/kaldır geri bildirimi eylemlerin yakınında korunur; hata oluşunca gizli satır tekrar görünür. XML blokları ve C7 odak korumaları değiştirilmedi. Developer33 hedefli test geçti; QA/PO askıda, yeni TV görsel doğrulaması yapılmadı.

**C7 TV cihaz kapanışı (05.11.2026):** Archive detayındaki gerçek odak kusuru düzeltildi: Oynat/Devam et etkinleştirildikten ve yerleşimden sonra, güncel yükleme/kullanıcı/lifecycle korumalarıyla tek odak denemesi yapılıyor; dokunma ve kullanıcının başka odağı korunuyor.3 regresyon eklendi. Bağımsız tam test52 sınıf/482 başarı; sekiz TV kontrolü UIAutomator odak kayıtlarıyla ve Listem hata kolu için ayrı native androidTest senaryosuyla tamamlandı. Test runner yalnızca test APK'sında ikinci favori okumasına hata verir; normal uygulamada hata anahtarı/export değişikliği/veritabanı müdahalesi yoktur. Taze Tester native1/1 sonucu bağımsız doğruladı, PO TV kapsamını kabul etti. Telefon ADB izni engelli kaldığından genel telefon/ürün kabulü BLOCKED; TalkBack konuşması kullanıcı isteğiyle kapsam dışı. Kanıt ve artifact kimlikleri CURRENT_STATE.md/VALIDATION_BACKLOG.md içindedir.

**Etkin kaynaklarda ortak arama (04.11.2026):** Sol çubuktaki **Ara** hedefi (2026-11-04 itibarıyla; eskiden Home üst arama simgesiydi) yeni, dışarıya kapalı `SourceSearchActivity` ekranını açar; örnek Keşfet filtresi ayrı kalır. Ekran etkin kaynaklardan sınırlı pencere yükler (Archive/Tilvids6, M3U/HLS en fazla200), güncel doğrulanmış içerikleri kaynak etiketiyle gösterir; yazdıkça yalnızca yerel Türkçe başlık filtresi uygulanır. Kapsam/eksik/hata metinleri tüm arşivin veya internetin aranmadığını açıklar. Mevcut doğrulama/kapak/kart/oynatıcı yolları kullanılır; seçimde kaynak sürümü/güncellik ve Tilvids çözümü sonrası tekrar kontrol edilir, süre dolan sonuç kaldırılır, stop işleri iptal eder. Sorgu/imleç/özet seçim anahtarı kaydedilir, ham akış adresi yeni duruma yazılmaz. Developer110 hedefli test geçti; QA/PO askıda, APK/cihaz/canlı sağlayıcı doğrulaması yapılmadı. Tam birleşik içerik/tür eşleştirme kataloğu değildir.

**Kaydedilen ekran durumunda Retry devamı (04.11.2026):** `HomeSourceShelves`, en fazla10 kaynak için yalnızca özet/parmak izi, sağlayıcı/sürüm ve sonraki indisi Android durum Bundle'ına kaydeder; ham katalog alanları yeni kayda eklenmez. Aynı kaynak ve liste geri geldiğinde manuel yeniden deneme konumu korunur, normal ilk/N2 kontrolü bu konumu ezmez. Değişen veya geçersiz kayıt baştan başlatılır; yeni Bundle kopyaları eski ekran işlerinin kaydı değiştirmesini engeller. Zorla kapatma sonrası kalıcılık garantisi veya otomatik tarama yoktur. Developer73 hedefli test geçti; QA/PO askıda, gerçek cihaz döndürme/yeniden oluşturma doğrulaması ertelendi.

**Yeniden denemede devam (04.11.2026):** aynı sıralı kaynak penceresinde kullanıcının açık Yeniden dene işlemi, önceki kontrolde gerçekten denenmiş adayların ardından devam edebilir; hata veren/takılan başlangıç adresleri her denemeyi yeniden tüketmez. Yalnızca bekleyen kontrol sırası döner; kart sırası, kimlikler ve ölçüm indisleri korunur. Tek devam indisi raf belleğindedir; liste/metadata/adres/sürüm değişiminde veya raf yeniden oluşturulunca sıfırlanır. N2 otomatik kontrolleri normal sırayı kullanır, kendiliğinden devam taraması yoktur. Developer84 hedefli test geçti; QA/PO ve cihaz doğrulaması ertelendi. Önceki F4 liste başı sınırlaması, değişmeyen pencere için açık yeniden deneme kapsamında bu geliştirmeyle ele alındı.

**F3 — Home durum erişilebilirliği (04.11.2026):** kaynak rafı durum metni Android `POLITE` canlı bölgesidir; ortak eşitlik kontrolü aynı metnin yeniden yazılmasını engeller. Kartlar tek tek doğrulanırken durum metni değişmez; nihai sonuç/hata/eksik kontrol metinleri korunur, durum yeni odak hedefi olmaz. Developer63 hedefli test geçti. QA/PO askıda; gerçek TalkBack sesi/duyuru zamanlaması ve cihaz kontrolü henüz yapılmadı.

**F4/F5 — sınırlı Home doğrulaması (04.11.2026):** Home'daki tüm sağlayıcılar mevcut8 saniyelik geçiş sınırını kullanır; M3U aday penceresi korunur, süre içinde doğrulanan kartlar kullanılabilir. Süre dolması veya denenmemiş erken-durdurma kalanı tamamlanmayan kontrol olarak belirtilir; Yeniden dene/Tümünü gör sunulur, otomatik devam döngüsü yoktur.200 üzerindeki kaynaklarda kart gösterilmiyorsa metin kaynakta kaç içerik olduğunu söyler; normal raf metni görünen kart sayısıdır. Developer66 hedefli test geçti. Kullanıcı isteğiyle QA/PO askıda; bu değişiklikler için APK/cihaz kontrolü yapılmadı. Sürekli hata veren liste başı kayıtlarının sonraki içeriklere erişimi engelleyebilmesi ayrı sınırlamadır.

**N2 — sınırlı TV kontrolü (04.11.2026):** güncel N2 debug APK'sı ayrı API30 TV emülatöründe kuruldu; bağımsız QA kumanda ile kaynak kartı, oynatma başlatmadan detay/Geri ile aynı kart odağı, kaynak yönetiminden dönüş ve yeniden açılışta verilerin korunmasını doğruladı. PO yalnızca bu cihaz akışını kabul etti. Gerçek TTL süresi dolması ve URL girişine özgü odak yolu cihazda denenmedi. Ayrıntı/artifact kimliği CURRENT_STATE.md ve VALIDATION_BACKLOG.md içindedir; önceki cihaz/APK yapılmadı notu bu takip kontrolünden öncesine aittir.

**N2 — oturum içi güncellik (04.11.2026):** `PlayabilityCoordinator` özgün kontrol penceresi üzerinden güncel kartları ve en yakın TTL bitişini hesaplar; tamamlanan kontrole bitiş zamanını yazar. `HomeSourceShelves` yüklenen pencereyi tutar, süre dolan kartları kaldırıp tek birleştirilmiş yeniden kontrol yapar; başarısız sonuçlar otomatik tekrar döngüsü başlatmaz. Ekran gizleme/durdurma, oynatıcıya geçiş ve kaynak değişimi bekleyen işleri iptal eder. Tıklamada ve Tilvids adres çözümü sonrasında tekrar güncellik denetlenir; TV odağı içerik kimliğiyle korunur, gerçek kumanda hareketi bekleyen odak dönüşünü iptal eder. Kaynak değiştirilirken eski kontrol iptalden önce geçersiz kılınır. TTL/probe politikaları, Room ve kullanıcı kayıtları değişmedi. Developer ve yeni bağımsız QA:7 sınıf/97 test başarılı; PO yalnızca kaynak kodu geliştirmesini kabul etti. N2 APK/cihaz/canlı sağlayıcı kontrolü yapılmadı; eski N1 APK'sı N2'yi içermez. Önceki askıdaki QA/PO ve engel açıklamaları kendi tarihsel kapsamlarına aittir; güncel durum CURRENT_STATE.md'dedir.

**V3-CATALOG-STORE-001 — kalıcı metadata indeksi (03.11.2026):** `data/catalog/CatalogIndexStore.kt`, Room/kaynak kaydından ayrı `filesDir/catalog_index/metadata.json` AtomicFile deposudur (sürüm1/512KiB/en fazla10 kaynak×10 görünür kayıt). Kaynağın SHA256 özeti, tam kayıt sürümü, metadata gözlem zamanı, doğrulanmış tür/sağlayıcı kimliği ve başlık saklanır; yalnızca bilinen açık Archive/Tilvids kapak yolları kalıcıdır. Akış adresi, geçici kart ID'si ve M3U/HLS için uydurma kalıcı kimlik saklanmaz; oynatma uygunluğu kaydı değildir. HomeSourceShelves canlı sonucu gösterdikten sonra ayrı iptal edilebilir işte kayıt yapar, dönüşte etkin kaynak/sürümle uzlaştırır. Depo bozulması/yazma hatası canlı ekranı engellemez; eski metadata tıklanabilir karta veya oynatma kararına dönüşmez. Kaldırılan/kapalı/eski kaynak sürümleri okumada hemen elenir; dosyadaki eski byte'lar sonraki uzlaştırmaya kadar kalabilir. Mevcut Room/kullanıcı verisi değişmedi. Son24 etkilenen test başarılı; önceki değişmeyen13 testle37 ilgili başarı farklı koşulardadır. Windows AtomicFile rename farkı test uyarlamasıyla belgelendi; gerçek Android dosya dayanıklılığı henüz doğrulanmadı. QA/PO/APK/cihaz/canlı sağlayıcı kontrolleri askıda.

**V3-DATA-001 — kimlik temeli (03.11.2026):** `data/catalog/ContentIdentity.kt`, doğrulanmış ContentId/ContentIdentity ile sağlayıcıya özgü SourceContentIdentity'yi ayırır. Ortak harici kimlik, içerik türünü de içerir; aynı TMDB numarasına sahip film/dizi çakışmaz. Archive feature_films kaydı MOVIE kimliği ve tam `archive:<id>` uyumluluk anahtarı taşır; Tilvids UUID yalnızca yerel/UNKNOWN kimliktir. M3U/HLS akış URL'sinden, adından veya liste sırasından kalıcı ContentId üretilmez; eşleme bekler. HomeSources bunları gerçek kart verisine bağlar; HomeSourceShelves Archive/Tilvids yönlendirmesini doğrulanmış sağlayıcı kimliğinden yapar, geçici UI seçim anahtarı ayrı kalır. ArchiveDetails, ArchiveProgressStore'un salt okunur kimlik köprüsünden mevcut favori/konumu okur; yazma anahtarları ve devam listesinden gizleme verisi değişmedi. Room/DAO/entity/Registry veya şema değiştirilmedi. Derleme +71 hedefli Developer testi başarılı; kalıcı ortak katalog/TMDB/uygunluk TTL'i/diğer kaynaklarda kalıcı ilerleme bu adımda eklenmedi. QA/PO/APK/cihaz/canlı sağlayıcı kontrolü askıda; kanıtlar VALIDATION_BACKLOG.md içindedir.

**V3 belge ayrımı (03.11.2026):** Kullanıcının isteğiyle görüşülen ürün kararları `FilmHub_V3_Urun_ve_Teknik_Tasarim.md` v0.2'ye işlendi; Blueprint v3.0 bu kayda yönlendirir ve eski v2 planını tarihsel olarak korur. Bu dosya **gerçek mevcut uygulamayı** anlatmaya devam eder. Tür rafları/sağ önizleme, kalıcı ortak içerik/uygunluk indeksi, TMDB ve gelişmiş oynatıcı seçenekleri uygulanmış sayılmaz. SOURCE-REGISTRY-001 sonrasında kullanıcı devam izniyle yalnızca yukarıdaki V3-DATA-001 kimlik temeli eklendi; sonraki aşamalar ayrıca kapsamlandırılır.

**SOURCE-REGISTRY-001 — bağımsız kaynak kaydı (2026-11-03):** `data/catalog/SourceRegistryStore.kt`, bu cihaza ait onaylı kaynakları `source_registry` tercih belgesinde tutar (sürüm1/en fazla10 kayıt/256KiB). `ui/SourceManagementActivity.kt` adres analizi→açık onay, etkinleştir/devre dışı bırak, yeniden analiz ve onaylı kaldırma akışını sunar; yalnızca bilinen Archive/Tilvids/M3U/HLS desteklenir. `SourceAnalyzer.kt` sınırlı katalog yanıtını veya HLS manifestini okur; sayılar ilk sayfa/sınırlı analiz sayısıdır, oynatma garantisi değildir. Ana sayfa artık URL geçmişinden kaynak üretmez; yalnızca etkin registry kayıtlarını gösterir ve değişen kaynak sürümünü yeniler. URL girişinden normal Aç, Yükle ve Sil geçmiş/gezinme işlerini korur, kendiliğinden kaynak eklemez. Eski açık Archive kaydı bir kez aktarılır; geçmişteki diğer adresler otomatik aktarılmaz. Kaydı kaldırmak Listem/ilerleme/gizleme verisini silmez; Room v1 ve kullanıcı geçmişi değiştirilmedi. Bozuk veya bilinmeyen kayıt sürümü sessizce sıfırlanmaz. Bu ilk altyapı adımı, tartışılan V3 ortak içerik/kimlik/TMDB/tam tasarımın uygulanması değildir. Test kanıtları VALIDATION_BACKLOG.md içindedir; QA/PO/APK/cihaz/canlı sağlayıcı kontrolleri askıdadır. Aşağıdaki URL geçmişinden otomatik Home rafı oluşturma açıklamaları tarihsel davranıştır.

**HOME-SOURCES-002 — gerçek kaynak rafları (2026-11-03):** Ana sayfanın örnek film/dizi rafları ve demo vitrini yerine kısa kaynak yönlendirmesi ve sağlayıcı adıyla gerçek içerik rafları eklendi. `data/catalog/HomeSources.kt`, kayıtlı Archive ile URL geçmişindeki desteklenen Tilvids/M3U/HLS adreslerini tekilleştirir; genel siteleri taramaz. Archive kaldırıldığında geçmişteki adres onu yeniden eklemez. En fazla10 kaynak/raf başına10 içerik ve2 eşzamanlı katalog işi kullanılır. `ui/catalog/HomeSourceShelves.kt` yükleme/boş/hata/yeniden deneme, bekleme süresi, yaşam döngüsü iptali ve kart/raf odağını yönetir. Archive kartı mevcut detaya; M3U/HLS ortak oynatıcıya; Tilvids kartı açık seçimden sonra güncel adres çözümlemesiyle ortak oynatıcıya gider. Kapaklar mevcut sınırlı yükleyiciden gelir; bulunamazsa yer tutucu kalır. İzlemeye devam et/Listem korunur; Keşfet hâlâ açıkça örnek katalogdur. Test kanıtları ve çalıştırılmayan kontroller VALIDATION_BACKLOG.md içindedir; Test/PO/APK/cihaz/canlı sağlayıcı doğrulaması bu geliştirmede askıdadır. Aşağıdaki demo ana sayfa açıklamaları tarihsel davranıştır.

**HOME-SHOWCASE-001 — devam turu, odak engeli kapandı (2026-11-02):** Kullanıcı önceki duraklamadan devamı onayladı. Analyst/Developer ölçümü, yerel Native çizim testlerinin dokunmatik modda başlamasının odak isteklerini reddettirdiğini kanıtladı; gerçek D-pad olayıyla mod değişince odak çalıştı. Her kumanda test penceresi artık giriş modunu açıkça kurup doğruluyor; ayrı dokunma testinde geciken verinin Arama odağını çalmadığı sınanıyor. Üretim kodu/dokunmatik koruma değiştirilmedi. Derleme +12 Showcase testi başarılı; önceki36 geçerli test yeniden çalıştırılmadı. Aşağıdaki6 başarısızlık tarihsel ve bu kanıtla kapalıdır. TV/mobil Kısa vitrin kodu ve hedefli Developer kontrolleri hazır; Test/PO/APK/cihaz doğrulaması askıda.

**HOME-SHOWCASE-001 — kabul tamamlanmadı / BLOCKED (2026-11-02):** Seçilen Kısa vitrin ana sayfası kaynak koduna uygulandı: kısa demo vitrini, gerçek İzlemeye devam et/Listem, yatay örnek film/dizi sıraları; Ana Sayfa/Keşfet/Listem/Kaynaklar navigasyonu. TV dar sol menü, tablet sol şerit, mobil alt menü kullanır; Filmler/Diziler Keşfet filtresindedir. Kaynak kısayolları kaydırılan alana taşındı. Vitrin/örnek sıralar mevcut kurgusal katalogdan gelir; otomatik Tilvids/M3U katalog akışı eklenmedi. **Derleme geçti, fakat son Showcase11 testinin6’sı odak nedeniyle başarısız:** TV etiketleri, film/favori dönüş odağı ve geciken favori verisinde Arama odağı. Yerel çizim motoru telefon/tablet boyut testlerini geçirdi; giriş modu kaynaklı test farkı yalnızca olasılık, kanıtlanmış kök neden değil. Düzeltme sınırında duruldu; tamamlandı/kabul edildi sayılmaz. Test/PO/APK/cihaz çalışması askıda, ayrıntılar VALIDATION_BACKLOG.md içindedir.

**DETAILS-OFFLINE-001 — güncel detay davranışı (2026-11-02):** Önceden görüntülenen Archive filminin başlık/tarih/süre/açıklama/lisans bilgisi ve yüklenmiş küçük kapağı sınırlı özel disk önbelleğinde tutulur (en fazla20 kayıt/6MiB). Bağlantı hatasında ve Yeniden dene sırasında kayıtlı bilgiler kaybolmaz; güncel uygunluğun doğrulanmadığı açıkça belirtilir. Oynat/Baştan başlat için güncel metadata gerekir; favori/izleme konumu bağımsızdır. Önbellekte olmayan/çıkarılmış veri geri getirilemez; eksik kapak yer tutucu kullanır, video indirilmez. Derleme ve iki hedefli koşuda71 ilgili test başarılı (son rapor31 test); Test/PO/APK/gerçek cihaz ve süreç ölümü kontrolleri askıda.

**URL-HISTORY-ACTIONS-004 — güncel düzen (2026-11-02):** Analyst ile değerlendirilen yeni geçmiş satırında TV/dokunmasız cihazlarda adres solda, Yükle/Sil ikonları sağda sürekli görünür; ikon hedefleri en az48dp ve odak beyaz çerçevelidir. Mobilde sola kaydırma ikonları açar, sağa kaydırma kapatır; üç nokta ve erişilebilirlik eylemleri kaydırmasız erişim sağlar. Aynı anda tek satır açılır; Geri önce açık satırı kapatır. Kaydırma tek başına işlem yapmaz; Yükle alanı doldurur, Sil seçilen kaydı kaldırır. Küçük resim yoktur. Derleme ve15 hedefli test başarılı (bir gizli-ikon tıklanabilirlik düzeltmesi sonrası). Test/PO/APK/cihaz doğrulaması askıda; aşağıdaki eski düğme yerleşimleri tarihsel kayıttır.

**URL-HISTORY-PLAIN-003 — son UI kararı (2026-11-02):** Kullanıcı URL giriş/geçmiş ekranındaki küçük resimleri istemedi. Bu ekran önceki sade adres + Yükle/Sil düzenine döndü; görsel alanı ve bu ekrandan görsel yükleme kaldırıldı. Film/video sonuçlarındaki kapaklar ve ortak tam ekran oynatıcı korundu. Aşağıdaki geçmiş kapağı açıklamaları yalnızca önceki tasarımı anlatır; güncel gereksinim değildir. Derleme +8 hedefli URL giriş testi başarılı; Test/PO/APK/cihaz çalışması askıda.

**SOURCE-PLAYER-002 tamamlandı (2026-11-02):** Tilvids ve M3U/HLS kartları Archive ile aynı tam ekran oynatıcıyı açar; Geri, hata/Retry, oran koru/ekranı doldur ve kontrol davranışı paylaşılır. Doğrudan videolar Archive kayıtlarına yazmaz; konum yalnızca oturum/ekran yeniden oluşturma süresince korunur. URL geçmişinde kaynak için ilk uygun video kapağı56x72dp olarak gösterilir; Yükle/Sil korunur. Kapak zaten yüklenen sonuçlardan seçilir, geçmiş ekranı katalog sorgulamaz. İmzalı/query içeren kapaklar sonuçlarda kullanılabilir ama geçmişe kalıcı yazılmaz; uygun kapak yoksa yer tutucu kalır. Kaynağı silmek kapağını da kaldırır. Developer derleme ve16 sınıfta121 hedefli test başarılı; cihaz/canlı kaynak doğrulaması, Test/PO ve yeni APK askıda. Önceki55/209 test sonuçları tarihsel kapsamları içindir.

**SOURCE-ARTWORK-001 tamamlandı (2026-11-02):** Tilvids sonuçları isteğe bağlı `thumbnailPath`, M3U kartları `tvg-logo` görselini mevcut başlığın üstünde gösterir. Eksik/bozuk/ulaşılamayan kapakta yer tutucu kalır; kartın seçilmesi veya oynatma engellenmez. Archive görsel yükleyicisi URL desteğiyle paylaşıldı; mevcut Archive yönlendirmesiz davranışı korundu. Boyut/bellek/istek sınırları, geri dönüş ve hızlı kaydırmada eski görseli engelleme/iptal korumaları mevcut. Developer derleme +8 sınıfta55 hedefli test başarılı. Canlı görseller, fiziksel TV/telefon/tablet görünümü ve oynatma denenmedi; Test/PO ve APK askıda. Ayrıntılı kanıt VALIDATION_BACKLOG.md içindedir.

**En son talimat (2026-11-02):** SOURCE-ARTWORK-001 kapsamında Tilvids ve M3U sonuçlarına küçük kapak görselleri ekleniyor. Analyst/Developer çalışması ve hedefli Developer kontrolleri açık; Test/PO ajanları, yeni APK ve cihaz çalışması askıda. Önceki doğrulama turu QA-012 sonrasında istenen teslimat için PO ACCEPTED ile kapandı; bu yeni geliştirme veya yayın onayı değildir. Birikmiş kaynak/notlar `a00e595` commit'inde kaydedildi. Kısa güncel kayıt [CURRENT_STATE.md](CURRENT_STATE.md) içindedir. Aşağıdaki eski onay, "son durum" ve "devam ediyor" ifadeleri tarihsel kayıttır; otomatik devam izni değildir.

**Son durum:** Kullanıcı güncel APK üretimini ve emülatör testlerini onayladı. Debug derleme15s başarılı; kurulu/üretilen SHA256 aynı: `278758F1A29892E3CA538E28B3D2D153251A5188C508B34BDBB9A2BF2975C666`. Bağımsız QA005, API30 TV ve API35 telefon/tablet düzeninde çalıştırılan katalog/arama/ayrıntı/geri dönüş, native video, FIT/ZOOM, döndürme ve bağlantı kaybı sonrası Retry kontrollerini geçti. İlk TV odak raporu, kontrol zaman aşımından sonra alınan XML'e bağlı yanlış bulgu olarak yeniden üretilemedi; Developer ve yeni Tester kumandayla ZOOM/FIT/Geri çalışmasını ayrı doğruladı, odak kodu değiştirilmedi. Test ayarları geri alındı, ilk iki izole oturum kapatıldı.

Son PO incelemesi tam kabulü medya oynatma hata/Retry ve ses/fiziksel cihaz kanıtı eksikliğiyle BLOCKED bıraktı. QA006 aynı APK'yla kalan uygulanabilir maddeleri (kumandayla seek, medya hatası/Retry ve mevcut ses yolu kanıtı) ses çıkışı açık yeni izole TV oturumunda kontrol ediyor. Önceki APK bekleme ifadeleri onay öncesindeki tarihsel durumu anlatır; gerçek fiziksel cihaz veya duyulan ses için henüz PASS yok.

**2026-10-30:** Kullanıcı birikmiş kontroller için Test ve PO ajanlarını yeniden yetkilendirdi; APK üretmeme talimatı sürüyor. Bağımsız **QA-003 zorunlu yeniden çalıştırmada güncel derlemeyi, 40/40 testi ve lint'i (0 hata/38 uyarı) geçti**. Önceki QA-001 erişim engeli normal Windows SDK/önbellek erişimiyle aşıldı. QA-002'deki eski tek düğmeli odak beklentisi, gözlenen Archive odağına göre iki düğmeyi de kesin olarak doğrulayan teste dönüştürüldü; üretim odağı değiştirilmedi. `app:tint` düzeltildi; kaynak/sorgu/oynatıcı UI için 12 test eklendi. Küçük Archive arama ve metadata örnekleri HTTP200 döndü; bunlar uygulama içi oynatma kanıtı değil.

Gerçek PO oturumu `/root/resumed_acceptance_po`, **yerel kontrol kapısını kabul etti, tam ürün kabulünü BLOCKED bıraktı**. Güncel uygulamada native video/ses/seek, gerçek TV girişleri, aktif oynatma kontrol zamanlaması, ağ/hata/iptal/yaşam döngüsü ve cihaz görünümü bekliyor. Toplam yeni QA oturumu **3**, Developer düzeltme turu **1**, PO incelemesi **1**. Tam kapsamın geçtiği iddia edilmez; güncel test APK'sı hazırlayıp TV emülatöründe devam etmek için önceki APK kısıtının kullanıcı tarafından kaldırılması gerekiyor.

Bağlı API 35 emülatöründe normal UI modu (`0x11`) gözlendi; kurulu uygulamanın kaynak sürümü doğrulanmadı. Mevcut `Television_720p_API_30` AVD'si ayrıca listelendi ama başlatılmadı. Bu kurulum güncel TV/oynatma doğrulaması olarak kullanılmadı. Yerel JVM/Robolectric kontrolleri, gerçek cihaz ve native video testlerinin yerine geçmez. Bu turda APK üretilmedi veya yüklenmedi.

Tamamlanan işler, ilk commit (`20110e6`), tarihsel kanıtların sınırları ve kontrol senaryoları [VALIDATION_BACKLOG.md](VALIDATION_BACKLOG.md) içinde kayıtlıdır. Aşağıdaki geliştirme bölümlerindeki "test yapılmadı" ifadeleri o geliştirme anının tarihsel kaydıdır; güncel doğrulama durumu bu üst bölüm ve takip dosyasından okunmalıdır. Gerçek cihaz/oynatma kanıtı birim testlerden ayrı tutulur.

## TILVIDS-001 — TILvids kaynak desteği

2026-11-02: https://tilvids.com/ adresi M3U veya mevcut iframe kalıbı olmadığından sonuç üretemiyordu; PeerTube API adaptörü eklendi. Yalnızca HTTPS tilvids.com/www kök adresi desteklenir; tüm PeerTube sitelerini otomatik tanıma eklenmedi. Kaynak ekranında20'şer kayıt ve en fazla100 video gösterilir; aşağı ilerleme/okla kullanıcı isteğine bağlı sayfalama yapılır. Kart görseli yer tutucudur.

Seçilen videonun güncel herkese açık ve canlı olmayan detayı alınır; uygun HLS, yoksa MP4 adresi doğrudan oynatıcıya gönderilir. WebView, otomatik oynatma veya giriş/parola/özel erişim aşma kullanılmaz; geçici akış adresi saklanmaz. Hata/Retry,429 bekleme, iptal, aynıUUID odağı ve sayfa dönüşü ele alındı. Mevcut M3U/HTML/Archive yolları korunur.

Root'un kullanıcı adresine yönelik canlı kontrolü listeAPI200 ve public detay alanlarının varlığını gösterdi; yeni Android oynatmasını kanıtlamaz. Developer ilk59/60, dar odak düzeltmesi sonrası18/18; toplam60 farklı test başarılı. Gerçek cihaz/video oynatma ertelendi; TIL-01–04 notları VALIDATION_BACKLOG içinde. Tester/PO ve APK üretimi askıda.

## M3U-CATALOG-001 — M3U listesini kaynak sonuçlarına aktarma

2026-11-02: Kullanıcının Downloads/M3uCatalogRepository.kt dosyası okunarak uygulamaya uyarlandı; özgün dosya değiştirilmedi. URL alanına .m3u liste adresi girilip Aç seçilince kaynak ekranında başlık ve yer tutucu görselli video kartları oluşur. Kart seçilince listedeki doğrudan adres oynatıcıya gider; WebView çözümleme ve otomatik oynatma yoktur. .m3u8 doğrudan girildiğinde HLS tek video olarak gösterilir, segmentler film listesine dönüştürülmez. Mevcut Archive/HTML yolları korunur.

Liste üst sınırları2MiB ve2000 benzersiz kayıt; başlık/EXTINF tırnak-virgül ayrımı, göreli adresin son yönlendirme tabanından çözümü, güvenli sınırlı yönlendirme,30s toplam süre ve iptal/bağlantı kesme eklendi. Geçmiş yalnızca liste URL'sini saklar; video URL listesi kaydedilmez. tvg-logo bilgisi okunur ama dış logo yükleme eklenmedi; kartta yer tutucu vardır. DASH bağımlılığı bulunmadığından .mpd kayıtları oynatılabilir listeye alınmaz; gerçek konteyner/codec desteği cihazda doğrulanmalıdır.

Developer derlemesi ve **47/47 hedefli test** ilk çalıştırmada başarılı. Gerçek liste/sağlayıcı/cihaz oynatma denenmedi; M3U-01–05 senaryoları VALIDATION_BACKLOG içinde. Kullanıcının staged/unstaged çalışması korunur; Tester/PO ve APK üretimi askıda.

## SOURCE-RESULTS-003 — URL'den kaynak/sonuç ekranına

2026-11-02 kullanıcı kararı: URL girişinden doğrudan oynatıcıya gidilmez. Normal site URL'si yeni Kaynak Sonuçları ekranını açar; inceleme/yükleniyor durumu, bulunan içerik kartı veya açık boş/hata/Retry gösterilir. Kart seçilince mevcut çözümleyici çalışır ve başarılıysa ayrı oynatıcı açılır. Internet Archive adresleri mevcut gerçek Archive kataloğuna gider; başka siteler Internet Archive olarak etiketlenmez.

Mevcut belirli iframe kalıbından en fazla bir içerik adayı bulunur; sitenin tüm filmlerini tarayan genel crawler eklenmedi. Göreli iframe adresi, yönlendirme sonrası gerçek belge tabanına göre çözülür. Kaynak gösteriminde query/fragment değerleri gizlenir, geçmişte girilen sayfa URL'si korunur. Geri/stop iptal eder; eski cevap oynatıcı açamaz, ekrana dönüş veya yeniden oluşturma otomatik oynatmaz. Bu karar aşağıdaki URL-ENTRY-002'nin Main üzerinden doğrudan çözümleme/oynatıcı yönlendirmesini değiştirir.

Developer derlemesi ve ilk34/34, dar düzeltmeler sonrası ilgili20/20 başarılı; toplam35 farklı testin geçerli kanıtı. Gerçek site/cihaz oynatma denenmedi; SOURCE-RESULTS senaryoları RESULT-01–05 olarak VALIDATION_BACKLOG içinde. Tester/PO ve APK üretimi askıda.

## URL-ENTRY-002 — URL girişi, geçmiş ve ayrı oynatıcı

2026-11-02: URL ile oynat ekranı giriş/geçmiş için düzenlendi; sürekli görünen boş oynatıcı ve10s kontrolleri kaldırıldı. Belirgin Geri ve sistem geri eylemi bekleyen isteği iptal/geçersiz kılar. Çözülmüş geçerli HTTP(S) video ayrı VideoPlayer ekranına aktarılır;10s ileri/geri, oynatma ve Geri oradadır. Mevcut Archive katalog yönlendirmesi korunur. Evrensel site çözümleme iddiası eklenmedi.

Son girilen10 geçerli sayfa URL'si ayrı özel tercihte tekilleştirilerek saklanır; normal query/fragment korunur, kullanıcı/parola içeren adresler kabul edilmez. Yükle yalnızca giriş alanını doldurur; açmak için ana eylem gerekir. Sil yalnızca URL geçmişini değiştirir; kaynak/favori/ilerleme/gizli kayıtlar silinmez. Çözülmüş stream URL'leri ve çerezler geçmişe yazılmaz; scraper URL logları kaldırıldı. Kaydetme hatası gösterilir.

Resolver tek sonuç/süre aşımı15s/iptal/WebView temizliği sağlar; stop sonrası eski sonuç oynatıcı açamaz. İptal edilen bloklayan Jsoup çağrısı mevcut10s sınırına kadar sürebilir; sonucu reddedilir. Developer derleme ve33/33 hedefli test, ardından dar Main6 ve yinelenen açılış kontrolü başarılı. Gerçek klavye/Geri/PiP ve site oynatma denenmedi; eski çıkış sorununun kesin cihaz nedeni doğrulanmadı. URL-01–05 senaryoları VALIDATION_BACKLOG içinde; Tester/PO ve APK üretimi askıda.

## SOURCE-MANAGE-001 — Archive kaynak kısayolu yönetimi

2026-11-02: Ana ekranın ortak başlığına48dp kaynak yönetimi simgesi eklendi. Açılan küçük pencere kayıt durumunu gösterir; açık eylemle Archive kaldırılır veya standart adresi yeniden eklenir. Pencere açma/kapatma ve zaten kayıtlı Archive kataloğunu açma tercih yazmaz. Ana düğme duruma göre Archive ekle / Archive aç olur; kaydetme başarısızsa hata/Retry gösterilir ve başarısız eklemeden sonra katalog açılmaz.

Kaldırma yalnızca kaynak kısayolunu temizler; favorileri, izleme konumlarını, gizli kayıtları ve bunların oynatılabilirliğini silmez. Yeni provider veya keyfi URL yönetimi eklenmedi; şema/bağımlılık değişmedi. Developer derleme ve kapsamlı yerel kontrol kanıtı32 farklı başarılı test (ilk31/32, yönetim fixture düzeltmesi sonrası5/5); gerçek cihaz ve disk süreç yeniden açılışı doğrulanmadı. SOURCE-01–05 senaryoları VALIDATION_BACKLOG içinde; Tester/PO ve APK üretimi askıda.

## DETAILS-COVER-001 — Detay kapağı ve uyarlanabilir yerleşim

2026-11-02: Archive detayına dekoratif kapak eklendi. Telefonda96×140dp görsel başlık/tarih/sürenin yanında,600dp ve üzeri genişlikte220×280dp kapak bilgi sütununun solundadır. Devam et/Oynat ve diğer eylemler açıklama/lisans metninden önce gelir. Eylemler gerçekten kalan alan ve yazı büyüklüğüne göre dizilir;600dp tablette üst-alt düzen, yeterli geniş TV alanında yatay düzen kullanılabilir.

Mevcut sınırlı Archive görsel yükleyicisi kullanılır; görsel yoksa yer tutucu kalır. Kapak yükleme metadata/favori hatalarından bağımsızdır; stop sırasında iptal edilir, dönüşte önbellekten/yeniden yüklenir; odak almaz. Demo detayın yerel görseli korunur. Developer kanıtı: ilk27/29, kapak düzeltmeleri sonrası ilgili3/3; toplam29 farklı testin başarılı sonucu. Gerçek cihaz/görsel servisi/bağımsız QA yapılmadı. Ayrıntılar COVER-01–04 altında; Tester/PO ve APK üretimi askıda.

## MYLIST-SEARCH-001 — Listem içinde başlık araması

2026-11-02: Listem'e kompakt arama alanı ve temizleme eylemi eklendi. Yazdıkça bellekteki favoriler filtrelenir; Ara/Uygula gerekmez, her tuşta veritabanı veya ağ isteği yapılmaz. Türkçe büyük/küçük harf ve boşluk normalizasyonuyla düz metin başlık eşleşmesi kullanılır. Listem boş, aramaya uygun sonuç yok ve depolama hatası ayrı durumlardır.

Arama metni, imleç ve ilgili odak yeniden oluşturmada saklanır. Detaydan dönüşte favoriler yenilenir ve aynı arama uygulanır; çıkarılan kayıt sonuçlardan kalkar. Yazarken odak arama alanında kalır. Görsel+başlıklı kartlar ve detaydan çıkarma davranışı korunur. Developer derlemesi ve **24/24 hedefli test** başarılı; gerçek cihaz/bağımsız QA yapılmadı. Kontroller LIST-SEARCH-01–05 olarak VALIDATION_BACKLOG içinde takip edilir; Tester/PO ve APK üretimi askıda.

## CONTINUE-HIDE-001 — İzlemeye devam et bölümünden gizleme

2026-11-02: Kullanıcı seçimiyle kayıtlı konum/favori korunarak gizleme eklendi. Karttaki ayrı kaldırma hedefi yalnızca bu bölümden gizler; gövdeye basmak doğrudan devam ettirir. Daha sonra oynatıcı başarılı ilerleme kaydı yazınca film yeniden görünür. Listem/favori ve metadata satırı silinmez, ilerleme sıfırlanmaz.

Gizleme uygulama özelinde saklanır ve izleme kayıtlarıyla aynı sıradan geçirilir; gizli kayıtlar görünen10 kartlık sınırı tüketmez. Hata halinde kart korunur ve Retry gösterilir. Kumandayla kart/kaldırma geçişi, dönüşte aynı hedef, kaldırma sonrası komşu kart veya güvenli ana ekran odağı ele alındı. Developer derleme ve **27/27 hedefli test** başarılı; gerçek cihaz/süreç sonlandırma/bağımsız QA yapılmadı. Kontroller HIDE-01–05 olarak VALIDATION_BACKLOG içinde; Tester/PO ve APK üretimi askıda.

## DETAILS-ACTIONS-001 — Ortak detay eylemleri

2026-10-30: Kullanıcının alt alta eylem düğmeleriyle ilgili geri bildirimi Analyst ve Developer tarafından uygulama öncesi değerlendirildi. Mevcut Devam et/Baştan başlat/Favori eylemleri ortak Archive detay ekranındadır; ana ekran, katalog ve Listem buraya aynı tasarımla ulaşır.

Dar ekranda kırmızı Oynat/Devam et ana eylemi, altında eşit genişlikte daha sakin Baştan başlat ve liste eylemi bulunur.600dp ve üzerindeki tablet/TV genişliğinde tek yatay grup kullanılır. Ana hedef en az56dp, ikinciller48dp; yazılar iki satıra büyüyebilir. Gizli eylemler boş slot bırakmaz; odak/basılma/devre dışı durumları ayrıdır. Medya ve favori hataları/yeniden deneme alanları ayrıdır; favori medya yokken de kullanılabilir. İş kuralları değişmedi.

Developer derlemesi ve **25/25 hedefli test** başarılı; gerçek cihaz görünümü ve fiziksel kumanda/dokunma doğrulanmadı. Test ayrıntıları ACTION-01–05 olarak VALIDATION_BACKLOG içindedir. Tester/PO ve APK üretimi askıda.

## CATALOG-TV-003 — TV alanı, aşağı yükleme ve Listem başlıkları

2026-10-30 kullanıcının TV ekran görüntüsüyle gösterdiği alan/kontrast sorunu sonrası Analyst ve Developer düzeni değiştirdi. TV kataloğu filtreler kapalı başlar; Ara/Filtreler düğmesiyle açılır, geçerli Uygula sonrası kapanır. Dikey TV boşluğu40dp yerine8dp; telefon dokunmatik düzende filtreler başlangıçta açıktır. Seçili ve açılan sıralama satırları beyaz yazılı koyu zemindir.

Daha fazla yükle metin düğmesi kaldırıldı: kullanıcı aşağı kaydırınca veya kumandayla son kartlara ilerleyince sonraki sayfa yüklenir. Cam görünümlü yuvarlak aşağı ok, devam edilebildiğini anlatır ve erişilebilir alternatif eylem sağlar. Başlangıç/yerleşim/kart ekleme kendi kendine sayfa indirmez; mevcut beş sayfa sınırı, hata/yeniden deneme ve bekleme kuralları korunur.

**Yeni kullanıcı kararı:** Listem kartlarında artık görselin altında isim bulunur; önceki yalnızca görsel kuralını değiştirir. Kart detay açar; listeden çıkarma detayda kalır. Developer kanıtı: ilk34/35, TV boşluk düzeltmesi sonrası ilgili19/19; değişmeyen16 testle toplam35 kontrol başarılı. Gerçek yeni TV görüntüsü/fiziksel kumanda doğrulanmadı. Tester/PO ve APK üretimi askıda; test ayrıntıları TV-UI-01–05 altında.

## ARCHIVE-FILTER-UI-002 — Belirgin Uygula akışı

2026-10-30 kullanıcı geri bildirimi sonrası Analyst ile düzen değerlendirildi: önceki Ara düğmesi tüm filtreleri uyguladığını anlatmıyordu. Başlık alanı genişletildi; Yıl ve Sıralama etiketli alanları birlikte gruplandı; tam genişlikte Uygula düğmesi tüm alanların altına taşındı. Tekrarlayan koleksiyon satırı kaldırıldı. Gösterilen sonuçların özeti iki satıra kadar açılır; taslak farklıysa Uygula'ya basılması gerektiğini belirten uyarı görünür.

Seçim yapmak tek başına veri yüklemez; Uygula veya klavyenin arama eylemi gerekir. Geçersiz yıl eski sonuçları korur; Temizle varsayılanları uygular. Developer derlemesi ve **25/25 hedefli test** başarılı; gerçek cihaz görünümü ve kullanıcının canlı veri sorununun nedeni doğrulanmadı. Yeni APK oluşturulmadı; kaynak düzeltmeleri eski APK içinde bulunmaz. Ayrıntı FILTER-UI-01–04 senaryolarında; Tester/PO askıda.

## ARCHIVE-FILTER-001 — Yıl ve sıralama filtreleri

2026-10-30: Archive kataloğunda isteğe bağlı dört haneli yıl (1000–9999) ve Popüler / Tarih yeni→eski / Tarih eski→yeni sıralaması eklendi. Başlık, yıl ve sıralama Ara/IME ile birlikte uygulanır; alan düzenleme veya sıralama seçimi tek başına istek göndermez. Geçersiz yıl eski sonuçları korur. Temizle tüm ölçütleri varsayılanlara döndürür. Yeni ölçütler ilk sayfadan başlar; Daha fazla/Yeniden dene uygulanmış ölçütleri kullanır. Taslaklar, uygulanmış durum, sonuçlar ve bekleme süresi yeniden oluşturmada saklanır.

Yıl filtresi [Archive tarih sorgusuna](https://archive.org/advancedsearch.php) dayanır; metadata tarihi eksik/yanlış olabilir, doğrulanmış yapım yılı değildir. Mevcut koleksiyon/medya/lisans koşulları korunur; eşitlikte kimliğe göre sıralanır. Developer derleme ve **23/23 hedefli test** başarılı; canlı sağlayıcı/cihaz/bağımsız QA yapılmadı. Test senaryoları FILTER-01–05 olarak VALIDATION_BACKLOG içinde; Tester/PO ve APK üretimi askıda.

## MYLIST-002 — Yalnızca görsel kartlar ve odak dönüşü

2026-10-30 kullanıcı kararı: Listem film kartlarında görünür isim, Aç veya Listemden çıkar düğmesi bulunmaz; yalnızca görsel/yer tutucu gösteren uyarlanabilir ızgara kullanılır. Kart, detay ekranını açar; listeden çıkarma detay ekranındaki favori eyleminden yapılır. Film adı erişilebilirlik etiketi olarak korunur. Bu karar, aşağıdaki FAVORITES-001 ve ARTWORK-001 bölümlerinin Listem Aç/Kaldır görünümünü geçersiz kılar.

Odak düzeltmesi, kimliği saklanan görsel kartın ekrana bağlanıp hazır olmasını bekler; dokunmatik kullanımda odak zorlamaz. Bekleyen istek yalnızca doğru kart odağı alınca veya kullanıcı etkileşimiyle sonlanır. Eski Kaldır düğmesine odak testi, yeni davranışa uygun kesin film kimliği/kart odağı kontrolüyle değiştirildi. Developer derleme ve **29/29 hedefli test** başarılı; Listem sınıfının 14 testi dahil. Önceki yerel odak hatası bu yeni sözleşmede düzeltildi; aşağıdaki eski BLOCKED ifadeleri tarihsel durumdur. Gerçek cihaz ve bağımsız QA/PO henüz yapılmadı. Ayrıntılar VALIDATION_BACKLOG içindeki LIST-01–05 senaryolarında; APK üretimi askıda.

## ARTWORK-001 — Tüm film kartlarında küçük görsel

**Kalıcı kullanıcı gereksinimi:** Archive kataloğu, ana sayfa ve Listem dahil her film kartında küçük bir görsel alanı bulunur. Gerçek görsel alınamazsa yer tutucu gösterilir; metin tek başına kartın son hali değildir. Ana sayfadaki demo içerik yerel görsel, Archive içerikleri doğrulanmış kimliğe bağlı küçük görsel kullanır.

Archive katalog ve Listem için eksik görsel yükleme tamamlandı. Mevcut boyut/ağ/bellek sınırları ve ekran/holder iptali korunur; görsel ayrı odak hedefi olmaz. Kart eylemleri değişmez: Archive/Listem detay açar, İzlemeye devam et doğrudan oynatıcıya gider. Developer derleme ve hedefli **8/8 testi** tamamladı; canlı görsel/cihaz testi yapılmadı. FAVORITES-001 odak testi ayrı açık konu olarak kalır; görsel geliştirmesi onun geçtiği anlamına gelmez. Doğrulama kaydı VALIDATION_BACKLOG içindedir.

## FAVORITES-001 — Archive Favoriler ve Listem

2026-10-30: Kullanıcı Archive içeriğini kaydetme, listeden açma ve kaldırma akışını seçti; kaynak uygulaması eklendi ancak bir odak testi çözülmediğinden tamamlanma BLOCKED. Mevcut Room `isFavorite` alanı ve Archive kimlik alanı kullanılıyor; şema ve bağımlılıklar değişmedi. Detaydaki favori eylemi medya oynatılabilirliğinden bağımsızdır. Favoriden kaldırmak ilerlemeyi silmez; oynatma kaydı da favoriyi korur.

Developer derlemesi geçti; ilk hedefli çalıştırma 56/57, son etkilenen Listem sınıfı 6/7 başarılı. Ekran yeniden oluşturulunca ikinci kaydın Kaldır düğmesi yerine Geri odakta kalıyor; nedeni doğrulanmadı. Test beklentisi korunuyor, deneme üretim yaması geri alındı ve kör düzeltmelere devam edilmedi. Gerçek cihaz/bağımsız QA kanıtı yok; ayrıntı VALIDATION_BACKLOG içinde.

Telefon/tablet/TV ana ekran düzenlerinden erişilen ayrı Listem ekranı, yerel Archive favorilerini Aç/Kaldır eylemleriyle gösterir. Aç, detay ekranına gider; İzlemeye devam et kartlarının doğrudan oynatıcıya gidişi korunur. Boş liste ve depolama hatası ayrı gösterilir; yazma başarısızlığı başarılı kayıt gibi sunulmaz. Listem bu aşamada metin ve eylemlerden oluşur; mevcut küçük görseller İzlemeye devam et bölümündedir. Kapsam ve doğrulama sonucu VALIDATION_BACKLOG içindeki FAV-01–05 senaryolarında takip edilir; Tester/PO ve APK üretimi askıda.

## RESUME-004 — Küçük görseller ve doğrudan devam etme

2026-10-30: Kullanıcı isteğiyle İzlemeye devam et kartlarına küçük görsel eklendi; kart artık detay yerine Archive oynatıcısını açar. Oynatıcı kimlikle güncel ilerlemeyi yükler; baştan başlatma uygulanmaz. Bu değişiklik RESUME-003 bölümündeki detay yönlendirmesini değiştirir.

Ana ekranın yerel kayıt sorgusuna, yalnızca görünür kartlar için sınırlı görsel istekleri eklendi; metadata/video çözümleme ana ekrana taşınmadı. Görsel, doğrulanmış kimlikten sabit HTTPS Archive adresiyle türetilir. Servis yolu için kaynak: [Internet Archive proje belgesi](https://github.com/internetarchive/dweb-transports/blob/master/ARCHIVEINTEGRATION.md). Görsel alınamazsa yer tutucu ve başlık kalır. Canlı servis/gerçek cihaz doğrulaması yapılmadı; tamamlanmış test sonucu VALIDATION_BACKLOG içinde ayrıca kaydedilir.

## RESUME-003 — Ana ekranda İzlemeye devam et

2026-10-30: Ana sayfaya, pozitif ilerlemesi olan Archive videolarını gösteren yatay bir bölüm eklendi; boşken ve Film/Dizi sekmelerinde gizlenir. Başlık/kimlik sırasına göre en fazla 10 yerel kayıt gösterilir; mevcut şemada tarih olmadığından son izlenen sırası değildir. Karta basınca Archive detay ekranı açılır. Ana ekran ağ isteği yapmaz; güncel oynatılabilirlik detayda kontrol edilir.

Oynatıcı gerçek başlığı ilerlemeyle birlikte saklar; eski kayıtlarda kimlik gösterilebilir. Tamamlanan videolar yenilemede çıkar. Liste mevcut katalog ızgarasından ayrıdır; dönüş odağı, kaldırılan kayıt için güvenli odak ve tekrar açılış koruması eklendi. Şema/bağımlılık değişmedi. Developer derleme ve hedefli **36/36 testi** tamamladı (Room sorgusu dahil); gerçek cihaz, disk yeniden açma ve süreç sonlandırma doğrulaması ertelendi. QA turu 0, PO askıda, yeni APK yok. Kontroller: VALIDATION_BACKLOG içindeki HOME-RESUME-01–05.

## RESUME-002 — Detay ekranında Devam et / Baştan başlat

2026-10-30: Oynatılabilir Archive içeriğinde kayıtlı ilerleme varsa **Devam et** ve **Baştan başlat**, yoksa **Oynat** gösterilir. Detay ve konum birlikte yüklenir; oynatıcıdan dönünce yalnızca ilerleme yenilenir. Yükleme/hata veya oynatılamaz içerikte eski eylemler gizlenir. Dar ekranlar için alt alta düğmeler ve ortak tekrar açılış koruması kullanılır.

Baştan başlat seçimi yalnızca yeni oynatıcı açılışında uygulanır; yeniden oluşturma, arka plandan dönüş veya Retry ilerlemeyi tekrar sıfırlamaz. Video hazır olmadan çözümleme başarısız olursa önceki kalıcı kayıt korunur. Developer derleme ve hedefli **19/19 testi** tamamladı (Detay 5, oynatıcı 9, kayıt deposu 5); bunlar yerel fixture kontrolleridir. Gerçek cihaz/native oynatma ve veritabanı yeniden açma ertelendi. QA turu 0, PO askıda; yeni APK üretilmedi.

## RESUME-001 — Archive videolarında kaldığın yerden devam etme

2026-10-30: Archive oynatıcısı aynı video yeniden açıldığında kayıtlı konumdan devam edecek şekilde geliştirildi. `data/archive/ArchiveProgressStore.kt`, mevcut Room v1 geçmiş tablosunda `archive:<identifier>` anahtarları kullanır; farklı videoların ve eski URL geçmişinin kayıtları ayrıdır. Veritabanı şeması ve bağımlılıklar değişmedi.

Konum, oynatıcı hazırken beş saniyede bir; duraklama, arka plana geçiş, kapanış ve oynatma hatası sırasında kaydedilir. Kayıt okunmadan medya çözümleme başlamaz; hazır olmayan oynatıcının geçici sıfır konumu eski ilerlemeyi ezmez. Tamamlanan video sıfırlanır; geçersiz veya bilinen süreyi aşan konum güvenli başlangıca döner. Bekleyen kayıtlar Activity yaşam döngüsü iptalinden bağımsızdır; ancak uygulama aniden sonlandırılırsa yalnızca tamamlanmış son disk kaydı garanti edilebilir. Yeni ana ekran rafı veya favori akışı eklenmedi.

Developer ön kontrolü: derleme ve hedefli **12/12 test başarılı** (5 kayıt deposu, 7 oynatıcı testi). Bu, bağımsız QA veya gerçek cihaz kanıtı değildir. Gerçek veritabanını yeniden açma, süreç sonlandırma ve native oynatıcıda devam etme kontrolleri ertelendi; senaryolar [VALIDATION_BACKLOG.md](VALIDATION_BACKLOG.md) içinde RESUME-01–06 olarak kayıtlıdır. Tester/PO ve APK üretimi askıda; eski APK bu geliştirmeyi içermez.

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
