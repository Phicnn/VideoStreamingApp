# FilmHub V3 — Güncel ürün ve teknik tasarım

> Sürüm: 0.3 — 10.11.2026
>
> Durum: Kullanıcıyla görüşülen ürün kararlarının proje kaydı; geliştirme ve test tamamlanma beyanı değildir.
>
> Kapsam: Android TV / Google TV, Android telefon ve tablet.
>
> Köken: Kullanıcının paylaştığı aynı adlı v0.1 belge ve bu görüşmedeki sonraki kararlar. Downloads altındaki özgün dosya değiştirilmemiştir. Bu proje kopyası güncel kararları birleştirir.

## 1. Belge sınırı ve diğer kayıtlar

- Bu dosya **hedef ürün davranışını** tutar. Uygulama izni veya test sonucu yerine geçmez. Her geliştirme, kullanıcının verdiği kapsam içinde mevcut kod incelenerek yapılır.
- `PROJECT_STRUCTURE.md`: gerçekten mevcut dosyalar, modüller ve davranışlar; hedefler uygulanmış gibi yazılmaz.
- `CURRENT_STATE.md`: güncel çalışma noktası, kısıtlamalar ve bir sonraki iş.
- `VALIDATION_BACKLOG.md`: gerçek test kanıtları ve henüz çalıştırılmamış kabul kontrolleri.
- En son açık kullanıcı talimatı önceliklidir. Eski v0.1 veya kaldırılmış Blueprint önerisi bu görüşmede değiştirilen kararı geri getirmez.

## 2. Ürün ve kaynak yaklaşımı

**Tek ürün, ortak ana sayfa ve birleşik içerik kataloğu.** Sayfanın tasarımı kaynağa göre yeniden üretilmez; kullanıcının etkinleştirdiği kaynaklardan gelen uygun içerikler ortak düzene yerleşir.

| Alan | Karar |
| --- | --- |
| Hazır kaynaklar | Önceden adaptörü hazırlanmış desteklenen kaynak seçenekleri. Kendiliğinden etkinleşmez; kullanıcı ekler. |
| Kaynaklarım | Kullanıcının bu cihazda onayladığı kalıcı kaynaklar. URL geçmişinden bağımsızdır. |
| URL ile ekleme | Adres → destek/yetenek ve sınırlı katalog analizi → sonuç özeti → Kaynağı ekle veya İptal. |
| İnternetten site bulma | Arama motorunda “film izle/dizi izle” arayıp ilk siteleri hazır kaynak saymak ilk sürümde yok. İleride keşfedilen siteler ancak analiz bekleyen aday olabilir. |
| Başlangıç adaptörleri | Mevcut Archive, Tilvids ve M3U/HLS desteğini koru. Herhangi bir URL'nin çalışacağı vaat edilmez. |
| Cihaz kapsamı | TV, telefon ve tablet kaynakları ayrı tutar. Cihazlar arası kaynak/favori/ilerleme senkronizasyonu ilk sürümde yok. Mevcut Android yedekleme politikası ayrıca değerlendirilmeden değiştirilmez. |

İlk açılışta kaynak yoksa **Hazır kaynak seç / URL ile ekle** yolları sunulur. Kullanıcı kaynak ekledikten sonra katalog dolar; boş raflar gizlenir.

Kaynaklarım ekranı (10.11.2026 revizyonu): başlık + açıklama, dinamik `Tümü / Etkin / Devre Dışı` filtreleri, tek yatay kaynak kartları ve ince alt bilgi satırı. Kartta tür rozeti, ad, host, `● Etkin · n içerik · Oynatma kontrol edilmedi` durumu, `İçeriği Gör` ve `⋯` bulunur. Ayrıntılar §6 "Kaynaklar" bölümündedir. Analiz/güncelleme durumu, bulunan kayıt ve güncel doğrulanmış içerik sayıları ile son kontrol zamanı yalnızca gerçekten ölçüldüyse gösterilir; ilk sayfa sayısı toplam katalog gibi sunulmaz.

- **Devre dışı bırak:** Kaydı korur, kaynağın katalog/oynatma katkısını kapatır.
- **Yenile:** Seçilen kaynağı kontrollü günceller; diğer kaynakların çalışmasını engellemez.
- **Kaldır:** Onaylanan kaynak kaydını kaldırır; favori ve izleme konumunu silmez. URL geçmişinden otomatik yeniden ekleme yapılmaz.
- URL geçmişindeki **Yükle** alanı doldurur, **Sil** yalnızca geçmişi değiştirir. Normal URL açma, kaynak kaydetme anlamına gelmez.

## 3. Ortak katalog ve içerik kimliği

Hedef ilişki: **Content → 0..N SourceContent / Availability → oynat anında PlaybackDescriptor**.

- Bir film/dizi için tek FilmHub içerik kimliği; sağlayıcı kayıtları bu kimliğe bağlanır.
- Güvenilir ortak harici kimlikle eşleştirme tercih edilir. Archive ID ve Tilvids UUID yalnızca kendi sağlayıcı alanında kimliktir; farklı sağlayıcılardaki aynı içeriği tek başına kanıtlamaz.
- Yalnızca başlık veya afiş benzerliğiyle otomatik birleştirme yapılmaz. Remake, yayın yılı, film/dizi/bölüm ve kurgu/sürüm ayrımları korunur.
- Belirsiz eşleşmeler ayrı kalır. Kaynaklarım'daki **Eşleşme bekleyenler** alanında aday başlık/yıl seçilebilir; seçim saklanır ve sonradan düzeltilebilir.
- **Filmler, Diziler ve Videolar** ayrı içerik türleridir. Türü belirsiz kayıtlar otomatik Videolar'a atılmaz; sınıflandırma bekler.
- Film/dizi/video türü bilinen ve oynatılabilirliği doğrulanan içerik, TMDB eşleşmesi bulunmasa da kaynak bilgileriyle gösterilebilir. Eksik afiş yer tutucu olur; yıl, tür, süre ve puan uydurulmaz.
- Dizi, sezon ve bölüm kimlikleri ayrıdır. İlişkili filmler koleksiyonu, TV dizisi sezonu değildir.

## 4. Metadata yaklaşımı

**TMDB**, ilk sürüm için ortak metadata adayıdır; entegrasyon henüz yapılmış sayılmaz. Kaynak oynatma erişimini sağlar; metadata hizmeti doğru eşleşme varsa afiş, açıklama, tür, yıl ve sezon/bölüm bilgilerini tamamlar. Türkçe veri mevcutsa tercih edilir.

- TMDB'nin ticari olmayan kullanımında ücretsiz API ve gerekli kaynak belirtimi koşulları vardır; API anahtarı gerekir. Ticari kullanım ayrıca değerlendirilir. [Resmî koşullar](https://developer.themoviedb.org/docs/faq)
- IMDb kimliği varsa TMDB üzerinden karşılık aranabilir. [Kimlikle arama](https://developer.themoviedb.org/reference/find-by-id)
- **TMDB puanı IMDb puanı diye etiketlenmez.** IMDb puanı ancak gerçekten uygun bir kaynaktan elde edilmişse gösterilir; yoksa alan gizlenir veya doğru kaynak adı kullanılır.
- IMDb sayfa kazıma, ücretsiz ve sınırsız resmî metadata erişimi varsayılmaz. Ücretli IMDb API ilk sürüm hedefi değildir.
- Anahtarların sağlanması/saklanması, önbellek politikası, eksik Türkçe verinin geri dönüşü ve kullanım şartları entegrasyon tasarımında netleştirilecektir.

## 5. Güncel oynatılabilirlik ve çevrimdışı davranış

**Ana katalogda yalnızca en az bir etkin kaynaktan güncel oynatılabilirliği doğrulanmış içerik görünür.** Metadata bulunması veya M3U'da bir URL olması yeterli değildir.

| Durum | Ana katalog | Kullanıcı kayıtları |
| --- | --- | --- |
| Keşfedildi / kontrol ediliyor | Henüz gösterme | Mevcut favori/ilerlemeyi koru |
| Doğrulandı, süresi geçerli | Göster | Koru |
| Süresi doldu | Yeniden doğrulanana kadar gizle | Koru |
| Uygun kaynak yok / geçici hata | Başka geçerli kaynak yoksa gizle | Durumu belirterek koru |

- Kontrol yöntemleri ve geçerlilik süreleri **sağlayıcıya göre** belirlenir. Kesin TTL veya sabit12 saat kararı verilmedi.
- Her kayıt için video başlatılmaz; sağlayıcının izin verdiği sınırlı ve anlamlı kontroller yapılır. Bu kontrol gerçek decoder/ses/görüntü başarısını kesin garanti etmez.
- **Oynat** anında uygun kaynaktan güncel akış tanımı alınır; geçici/imzalı medya URL'si içerik kimliği olmaz.
- İnternet kesildiğinde doğrulaması hâlâ geçerli kartlar görünür kalabilir; bu çevrimdışı video oynatma sözü değildir. Süresi geçenler gizlenir.
- Çevrimdışı durum ve Yeniden dene açık gösterilir. Önceden kaydedilmiş detay bilgileri, Listem ve ilerleme korunur.

## 6. Navigasyon ve ekran düzenleri

### Ortak menü

- **TV:** Sol menüde Ana Sayfa, Keşfet, Filmler, Diziler, **Anime**, Listem, Kaynaklar ve Ara; en altta sabit Ayarlar dişlisi. `UI-ANIME-001` kararı doğrultusunda Anime birinci sınıf içerik kategorisidir; Diziler ile Listem arasındadır. Kaynak kurma/yönetme ayrıca mevcut Kaynaklar ve Stremio ekranlarındadır. Görünür odak, D-pad ve Back zorunlu.
- **UI-ANIME-001 sınırlı revizyonu:** Yalnız bu Anime entegrasyonuna izin verilen değişiklikte ana Anime yüzeyinde mevcut keşif/poster kabuğu, gerçek manifest tür çipleri ve gridin dışında kalan More oku kullanılır; teknik manifest/provider/search/Apply denetimleri normal Anime görünümünde yer almaz. Ayrı teknik katalog ekranı korunur ve aynı controller/platform-store parser durumu paylaşılır. Sağlayıcı tür/ID’leri opaktır, TMDb kimliğine dönüştürülmez. Diğer ekranların teması, kart/font odak ölçüleri ve genel kaynak/oynatıcı tasarımı değiştirilmez.
- **Home önizlemesi:** Anime metadata rafı Diziler ardından ve Listem öncesindedir. "Tümünü gör" aynı ana Anime bölümünü açar. Uyumlu olmayan kaynaklar için boş raf üretilmez. Bu raf metadata önizlemedir; kurulum ya da oynatılabilirlik yetkisi vermez.
- **Telefon revizyonu:** `UI-ANIME-001` mevcut mobil alt menü scroll container’ına Anime ekler; Film/Dizi türlerinin denetimi ve genel yerleşim bu iş paketinde yeniden tasarlanmaz. Gerçek telefon/tablet cihaz doğrulaması yapılmamıştır; burada görsel/fiziksel cihaz onayı iddia edilmez.
- **Telefon:** Alt menüde Ana Sayfa, Keşfet, Filmler, Diziler, Listem ve Ara; kaynak/oynatma yönetimi ile Ayarlar başlıktan erişilir.
- **Tablet:** Pencere alanına göre uyarlanan gezinme; geniş yerleşimde yan menü ve önizleme kullanılabilir.
- Arama üstte kolay erişilebilir olur. Mockup ölçüleri kesin dp şartnamesi değildir; cihazda ölçülerek uygulanır.

### Ana Sayfa, Filmler ve Diziler

Ana Sayfa sırası: **İzlemeye Devam Et → Keşfet → Son Eklenenler → Aksiyon/Komedi/Bilim Kurgu gibi tür rafları**.

- İlk sürümde **kişisel öneri algoritması yok; Önerilenler yerine Keşfet** kullanılır. Keşfet etkin kaynakların uygun içeriklerinden oluşur, bağımsız oynatılamaz metadata kataloğu değildir.
- Büyük kalıcı hero yerine içeriklere alan bırakan **kısa vitrin / kompakt üst alan** yaklaşımı korunur.
- Filmler ve Diziler ana ekranları, Keşfet ile aynı **"Tür seç" çip satırını** kullanır (uygulanan
  revizyon, 10.11.2026): `Tümü` + gerçek türler, sağa sabitlenmiş **Tüm türler ›** taşması ve
  **İçerikler** özet satırı. Kısa TV'de çipler kompakt ölçektedir (28 dp / 13 sp) ve bölüm başına tür
  seçimi korunur. Yıl/sıralama filtresi yoktur; arama ayrı arama yüzeyindedir. Önceki filtreli dizi
  taslağı bu kararla değiştirilmiştir.
- Diziler'de devam edilenler, Keşfet, Son Eklenen Diziler, Komedi/Dram/Bilim Kurgu gibi dizi rafları bulunabilir. Aynı dizi sezon/bölüm başına ayrı katalog kartı olmaz.
- **Tür başlığı / Tümünü gör ›** o türün bütün uygun kayıtlarını açar. Geri dönüşte aynı raf, kart odağı ve kaydırma konumu korunur. Bu alt listenin ek yıl/sıralama kontrolleri kesinleştirilmedi.
- Bir içerik birden fazla türde olabilir; kaynak/metadata türü bilinmiyorsa tahmin edilmez. Boş raf gösterilmez.

### Kısa önizleme ve kart davranışı

- TV/uygun geniş tablette seçilen kartın **sağında sabit kısa bilgi paneli**: ad, yıl, süre/sezon sayısı, türler, varsa doğru kaynağı etiketlenmiş puan,2–3 satır açıklama.
- Panel kartların üstünü kapatmaz. TV'de odak, bilgisayarda kısa hover beklemesiyle güncellenir; hızlı gezinmede titreşen popup oluşmaz.
- Telefonda hover gerektiren işlem olmaz; film/dizi kartına dokununca detay açılır. Dar ekran önizleme uyarlaması ayrıca tasarlanır.
- Katalog film/dizi kartı **detay açar**. İzlemeye Devam Et kartı **doğrudan kayıtlı konumdan oynatır**. Geri, önceki konum/odağı korur.

### Dizi detayı

- Kapak/backdrop, ad, açıklama, tür ve varsa puan; ana eylem **Devam et · S1 B3** veya izlenmediyse İlk bölümü oynat.
- Sezon seçici ve küçük görselli bölüm listesi; bölüm adı, mevcut süre ve izleme ilerlemesi.
- Bölüme basınca doğrudan oynatıcı; geri dönüşte aynı sezon/bölüm odağı.
- En az bir güncel uygun bölüm varsa dizi katalogda gösterilebilir. Detayda uygun kaynağı olmayan bölümler durumlarıyla görülebilir.
- Yarım bölüm kullanılamıyorsa başka bölüme sessizce atlama. Bölüm tamamlandıysa sıradaki uygun bölümü öner; bölüm sonunda Sonraki bölüm düğmesi ve ayardan yönetilen otomatik geçiş. Otomatik geçişin başlangıç varsayılanı henüz belirlenmedi.

### Videolar

- Film/dizi olmayan, sınıflandırılmış videoların ayrı alanı. Yatay küçük görseller, başlık ve varsa süre.
- Devam Et, Son Eklenenler ve kaynakta gerçekten bulunan Eğitim/Teknoloji/Belgesel gibi kategoriler kullanılabilir. Video belgeseli ile belgesel film/dizi türü karıştırılmaz.
- IMDb/sezon bilgisi zorla eklenmez. Kart doğrudan ortak oynatıcıyı açar; mevcut konum varsa devam eder. Geri aynı kart/kaydırmaya döner.

### Arama ve Listem

- **Arama:** Tek alan tüm etkin kaynakların ortak kataloğunu arar. Tümü / Filmler / Diziler / Videolar ve Aksiyon/Komedi gibi tür filtreleri vardır. Sonuçlar tekilleştirilmiş ve güncel uygun kaynağı olan kayıtlardır.
- **Listem:** Katalogun içinde, sol menü görünür kalarak açılan gömülü panel (uygulanan revizyon,
  10.11.2026): dört sütunlu büyük poster ızgarası, TMDB-önce kapak, boş liste mesajı; Back paneli kapatır
  ve Ana Sayfa'yı yeniden çizer, menüdeki Listem vurgusu kalkar. Ayrı `ArchiveMyListActivity` sınıfı
  kod tabanında durur ancak güncel gezinme onu kullanmaz. Tümü / Filmler / Diziler / Videolar sekmeleri
  hedeftir; gömülü panelde henüz uygulanmadı. Film/dizi detay, video doğrudan oynatıcı açar.
- Uygun kaynak kalmasa da favori içerik kaydı korunur; Şu an uygun kaynak yok durumu gösterilir. Güvenilir eşleşen yeni kaynak bulunduğunda aynı karta bağlanır; tekrar favori eklemek gerekmez.
- Mevcut devam listesinden gizleme, konumu koruma ve yeniden izleyince görünme davranışı korunur; sıfırdan yazılmaz.

### Kaynaklar (Kaynak Yönetimi) — onaylı revizyon, 10.11.2026

Amaç: kaynak ekleme/analiz etme, etkinleştirme, yeniden analiz, detay ve kaldırma işlemlerini az
düğmeyle, net durum göstergeleriyle ve TV kumandasına uygun odakla sunmak. Tasarım siyah-kırmızı
kimliği korur (`#09090B` zemin, `#19191E` kart, `#E50914` vurgu, `#FFFFFF` / `#A1A1AA` metin).

- **Başlık alanı:** Solda geri düğmesi (←), "Kaynaklar" başlığı ve "Film ve dizi kaynaklarını buradan
  yönet." açıklaması; sağda marka bloğu ve kırmızı **+ Kaynak Ekle**.
- **Filtreler:** `Tümü (n)` · `Etkin (n)` · `Devre Dışı (n)`; sayılar kayıt defterinden türetilir,
  seçili filtre görünür biçimde işaretlenir. Filtre değişimi odak bağlamını korur.
- **Kaynak kartı:** Tek yatay kart; solda tür rozeti (M3U/HLS/IA), ortada ad ve host, altında
  `● Etkin · n içerik · Oynatma kontrol edilmedi` (devre dışıysa durum açıkça belirtilir); sağda
  **İçeriği Gör** ve **⋯**. Kartlar genişlik/hiza bakımından tutarlıdır; liste dikey kaydırılır.
- **⋯ işlem menüsü:** Yeniden Analiz Et · Kaynak Detayları · Devre Dışı Bırak / Etkinleştir ·
  Kaydı Kaldır. Kaldırma öncesi onay penceresi zorunludur; menü Back ile kapanır ve odak `⋯`'ye döner.
- **Kaynak ekleme (modal):** "Yeni Kaynak Ekle" başlığı, URL alanı, tür ipucu
  (Otomatik Algıla / M3U / HLS / Internet Archive), bilgi notu, **İptal** ve **Kaynağı Analiz Et**.
  Analiz sırasında ilerleme gösterilir; başarıda bulunan içerik sayısı ve **Kaynağı Ekle** onayı,
  başarısızlıkta anlaşılır açıklama (teknik ayrıntı detay görünümünde) sunulur. Otomatik kayıt yoktur.
- **Kaynak detayları:** Sağ panel görünümünde tür, adres/host, etkinlik, bulunan içerik, katalog analizi,
  oynatma durumu **Doğrulanmadı** ve varsa son hata; **İçeriği Gör** / **Yeniden Analiz Et**.
- **Alt bilgi:** Tek satır, 10–11 sp, `#71717A`, sayfa zeminiyle aynı, sol alt; kart/panel değildir.
- **Durum dili:** "Etkin", "analiz başarılı" ve "oynatma doğrulandı" birbirinden ayrıdır. Katalog
  analizi oynatma kanıtı değildir; uygulama gerçek oynatma testi yapmadıkça "Çalışıyor/Oynatılabilir"
  denmez. Host gösterilir; sorgu parametreleri gösterilmez.

**Uyarlanabilir davranış (uygulama durumu):**

| Ortam | Davranış |
| --- | --- |
| TV / Google TV (D-pad) | Aşağı: başlık/filtrelerden ilk karta; kartlar arası Yukarı/Aşağı otomatik kaydırmayla; kart içinde Sol/Sağ `İçeriği Gör` ↔ `⋯`; OK çalıştırır; Back menü/modal kapatır ve odağı açan öğeye döndürür; belirgin beyaz odak çerçevesi. |
| Telefon (<600 dp) | Dikey kaydırma ve dokunma; kart eylemleri dar genişlikte ikon olarak; tam genişlikte `+ Kaynak Ekle`; modal ortalanır; hover'a bağımlı işlem yok. |
| Tablet (≥600 dp) | Geniş başlık düzeni, etiketli kart eylemleri; ortalanan ekle modalı ve sağ panel detay; TV'deki içerik hiyerarşisi korunur. |

Uygulanmış dosyalar ve odak mekanizması `PROJECT_STRUCTURE.md` §3'te; açık doğrulamalar
`VALIDATION_BACKLOG.md` "Kaynaklar" bölümündedir. Telefon (<600 dp) ve tablet/TV (≥600 dp) düzenleri
uygulanmıştır; döndürmede filtre, kaydırma konumu, odaklanan kart ve açık diyalog geri yüklenir
(birim testli). Bu davranışların cihaz doğrulaması ile dokunma/TalkBack kontrolleri henüz açıktır.

## 7. Ortak oynatıcı

Mevcut **Media3/ExoPlayer** altyapısı korunur. İlk format kapsamı MP4 + HLS; DASH ilk sürümün zorunlu işi değildir. Web/iframe oynatıcı nihai ürün oynatıcısı değildir.

- Alt alan: ilerleme çubuğu, oynat/duraklat/seek; ardından **Kalite · Kaynak · Ses dili · Altyazı · Görüntü**.
- TV'de kumandayla gezilen seçenek paneli; mobilde dokunmatik/alttan açılan menü. Desteklenmeyen veya anlamsız tek seçenekli kontroller gösterilmez.
- Kalite varsayılanı **Otomatik**; yalnızca akışta ve cihazda gerçekten kullanılabilen seçenekler. Yüksek çözünürlük tek başına üstünlük değildir.
- Ses/altyazı tercihleri bu cihazda sonraki içerikler için hatırlanır. Tercih edilen ses yoksa mevcut varsayılan; tercih edilen altyazı yoksa kapalı. Oynatıcıda Altyazı Kapalı seçilebilir.
- Görüntü: Oranı koru / Ekranı doldur. Kaynak gerçekten sunmuyorsa ses, altyazı veya kalite varmış gibi gösterilmez.
- Kullanılmadığında kontroller gizlenir; panel içinde seçim yapılırken erişim kesilmez. Kesin zamanlama cihazda doğrulanır.

### Altyazı paneli (uygulanan revizyon, 11.11.2026)

- Panel sırası: **Altyazılar → Altyazı Seçimi → Yazı Boyutu → Arka Plan**. Koyu, yarı saydam
  oynatıcı popup'ı; odaklı satır beyaz çerçeveli, seçili satır `✓` ile işaretli.
- Altyazı Seçimi: **Kapalı**, **Otomatik**, gömülü altyazı izleri ve aktif indirilen altyazının dosya
  adı. Uzun dosya adları satırda ellipsis yerine sarmalanır; tam ad satır metninde ve
  `contentDescription`'da erişilebilir kalır.
- **Altyazı Ara** metin alanı değil butondur; mevcut Wyzie/Türkçe arama akışını tetikler, sonuçlar aynı
  panelde listelenir. Seçim başarılıysa sonuç listesi kapanır, panel seçili dosya adıyla açık kalır;
  yükleniyor/boş/eşleştirilemedi/hata durumları korunur. API parametreleri, kimlik doğrulaması ve
  indirme mekanizması değişmez.
- **Yazı Boyutu:** Küçük / Orta (varsayılan) / Büyük segmented control; değer oynatıcı yüksekliğine
  oranla uygulanır, **14–44 dp aralığına kenetlenir** (orta kademe baskın olmaz), 24 dp yatay güvenli
  boşluk ile uzun satırlar taşmaz ve cue görüntünün altına yakın durur (alt pay 0.03); tam ekran/mobil ve
  oynatıcı yeniden boyutlandığında yeniden ölçeklenir. Değişiklik anında SubtitleView'a yansır.
- **Arka Plan:** Siyah (varsayılan) / Şeffaf; yalnız altyazı metnini etkiler, videoyu ve kontrol
  panelini değiştirmez.
- Boyut/arka plan tercihi cihazda `player_subtitle_settings` ile saklanır ve sonraki açılışlarda uygulanır.
  Seçili altyazı adı aktif videoya aittir; video değişince taşınmaz. Kapalı/Otomatik seçimi indirilmiş
  izi kaldırır, böylece eski dosya sonradan kendiliğinden seçili görünmez.

### Kaynak seçimi ve hata

1. **Eleme:** Etkinlik, güncel doğrulama, erişim ve cihaz/format uyumluluğu zorunlu.
2. Tercih edilen ses dili/altyazı.
3. Kaynağın yakın dönem oynatma başarısı.
4. Ağa uygun kalite; eşitlikte kararlı sıra.

Tek uygun kaynakta seçim ekranı zorunlu değildir. Kullanıcı oynatıcının Kaynak panelinden manuel değiştirebilir.

Kaynak oynatma sırasında hata verirse aynı içerik/edition için uygun alternatife **bir kez** otomatik geçiş denenir; konum güvenilir şekilde korunabiliyorsa taşınır ve Alternatif kaynağa geçiliyor mesajı gösterilir. Farklı kurgu/süre/sürüme körlemesine geçilmez. Uygun alternatif yoksa veya deneme başarısızsa **Yeniden dene / Kaynak seç / Geri dön**; sonsuz tekrar yok.

## 8. Geçiş, koruma ve mimari sınırlar

- Kotlin + Activity/XML + ViewBinding, mevcut repository/Media3 ve odak davranışları korunur. V3, Compose'a geçiş veya uygulamayı yeniden yazma gerekçesi değildir.
- UI sağlayıcı HTML seçicilerini veya segment ayrıntılarını bilmez. Adaptör katalog/metadata normalleştirir; çözümleyici oynatma tanımı verir.
- Kaynak bazlı kimlik ile ortak Content/Season/Episode/Availability modelleri ayrılır; kalıcı model alanları, Room geçişi ve metadata önceliği uygulama tasarımında belirlenir.
- Mevcut Archive favori/ilerleme `archive:<identifier>` anahtarları ve ayrı gizleme tercihleri korunur; önce eklemeli eşleme/alias önerilir. Güvenilmeyen eşleşme kullanıcı verisini birleştirmez veya silmez.
- Veritabanı yükseltmesi öncesi sürümlü migration, tekrar çalıştırma güvenliği, yedek/doğrulama ve kurtarma planı gerekir. Eski APK'ya doğrudan dönüş garanti edilmez.
- Geçici medya URL'si kimlik olmaz; sorgu/token/çerez loglanmaz. Yeni keşif/QR ağ sınırları ayrı değerlendirilir. Erişim kontrolü veya DRM aşılmaz; her site için katalog/Media3 desteği vaat edilmez.
- İki eşzamanlı katalog işi korunabilir. Mevcut10 kart/raf sınırı ilk görünüm sınırıdır; gelecekteki kalıcı kataloğun kapasitesiyle karıştırılmaz.

## 9. Korunacak / genişletilecek / yeni

| Korunacak | Genişletilecek | Yeni |
| --- | --- | --- |
| Mevcut sağlayıcı adaptörleri ve sınırlı ağ/görsel yükleme | Ortak adaptör sözleşmeleri | Birleşik Content/Availability indeksi |
| Media3 tam ekran, Retry, FIT/ZOOM, yaşam döngüsü | Kalite/kaynak/dil/altyazı ve tercih saklama | Kaynak sıralama, tek alternatif geçiş |
| Archive favori/ilerleme/gizleme | Kaynaktan bağımsız kalıcı kullanıcı durumu | Güvenilir eşleştirme, manuel inceleme/düzeltme |
| Mevcut mobil/TV uyarlamaları ve odak geri dönüşü | Tür rafları, arama, Listem, gerçek sezon/bölüm | Sağ önizleme ve Videolar alanı |
| URL geçmişi | Normal gezinmeden ayrı analiz/onay yolu | Bağımsız Source Registry temeli uygulanmış; kabul kapsamı aşağıda |

## 10. İlk sürüm, sonraki aşamalar ve mevcut gerçekleşme

**İlk sürüm hedefi:** Onaylı kaynak yönetimi, ortak/tekilleştirilmiş güncel oynatılabilir katalog, metadata eşleştirme, raflı ekranlar, arama/Listem, gerçek dizi bölümleri, tek Media3 yolu, kaynak seçimi ve mevcut kullanıcı verisinin korunması.

**Sonraya bırakılanlar:** İnternetten site keşfi, ek site adaptörleri, kişisel öneri sistemi, cihazlar arası senkronizasyon, DASH ve TV'yi telefondan QR ile yönetme. **QR ancak temel katalog ve oynatıcı tamamlandıktan sonra** ele alınır; yerel ağ/HTTPS relay seçilmedi, backend otomatik zorunlu değildir.

**Önerilen sıra:**

1. Bağımsız kaynak kaydı ve onaylı ekleme.
2. Ortak içerik modeli, sağlayıcı kimliği ve mevcut kayıtlarla güvenli eşleme/geçiş.
3. Sağlayıcı bazlı oynatılabilirlik/TTL ve metadata eşleştirme; belirsizlerin inceleme kuyruğu.
4. Ortak katalog ekranları, tür rafları, kısa önizleme, arama/Listem ve gerçek sezon/bölüm akışı.
5. Ortak ilerleme, kaynak sıralama/geçiş ve oynatma tercihleri; cihaz kabulü.

**03.11.2026 gerçekleşme:** **SOURCE-REGISTRY-001** uygulanmıştır: sürümlü10 kayıtlık kaynak deposu, analiz/onay/yönetim, yalnızca etkin kayıtlardan Home, eski açık Archive kaydının bir kez aktarımı. Analiz ilk sayfa/M3U/HLS manifest okumasıdır; **V3 oynatılabilirlik doğrulaması değildir**. Ardından kullanıcı devam izniyle **V3-DATA-001 kimlik temeli** eklenmiştir: Home kartlarında tür/sağlayıcı ayrımlı kimlik, türü de içeren harici kimlik anahtarları, eski Archive favori/konumunu okuyan salt okunur uyumluluk köprüsü. Tilvids yerel/UNKNOWN, M3U/HLS kalıcı ContentId olmadan eşleme bekler; ortak kalıcı katalog veya sağlayıcılar arası veri birleştirme henüz yoktur. Room v1, yazma anahtarları ve gizleme tercihleri değiştirilmedi. Son kimlik adımında derleme ve71 hedefli Developer testi geçti; bu tam V3 kabulü değildir. Bağımsız QA/PO, yeni APK, cihaz/canlı sağlayıcı kabulü yapılmadı. Ayrıntılar CURRENT_STATE ve VALIDATION_BACKLOG'dadır.

Sonraki **V3-CATALOG-STORE-001** adımında ayrı ve sınırlı kalıcı metadata indeksi eklendi: AtomicFile/512KiB/10 kaynak×10 görünür kayıt; başarılı canlı yüklemelerden başlık, doğrulanmış kimlik ve güvenli bilinen kapak bilgisi. Kaynaklar digest+tam kayıt sürümüyle uzlaştırılır. İndeks video/oynatma adresi saklamaz ve metadata'dan tıklanabilir/oynatılabilir kart üretmez; gözlem zamanı TTL veya uygunluk kanıtı değildir. Son24 etkilenen Developer testi geçti; değişmeyen13 önceki başarıyla37 ilgili test farklı koşulardadır. Windows test ortamının AtomicFile rename farkı için test uyarlaması ve gerçek Android dosya dayanıklılığı sınırı VALIDATION_BACKLOG'da kayıtlıdır. Tam ortak Content/Availability kataloğu henüz yoktur.

Diğer görseller/davranışlar hedef tasarımdır; üretim koduna veya tamamlanmış test sonucu olarak aktarılmış sayılmaz. Mevcut kaynak etiketli Home rafları ile bu belgedeki birleşik tür rafları aynı özellik değildir.

## 11. Açık uygulama ayrıntıları

- Sağlayıcı başına doğrulama yöntemi/TTL, senkronizasyon takvimi, sayfa/iş bütçesi.
- Content/edition kimliği, TMDB eşleşme güven ölçütleri ve manuel düzeltmenin kullanıcı durumuna etkisi.
- Kalıcı katalog/metadata şeması, migration/backup/kurtarma adımları; M3U gibi kararlı ortak kimliği olmayan içeriklerin ilerleme anahtarı.
- Ses/altyazı tercih deposu, otomatik bölüm geçişi varsayılanı, kaynak başarı ölçümü/timeout ayrıntıları.
- Türün tümünü göster alt ekranındaki ek sıralama seçenekleri ve dar ekran önizleme davranışı.
- TMDB anahtarı/koşullar/atıf/önbellek politikası ve güvenilir IMDb puanı için varsa ayrı veri yolu.

Bu ayrıntılar geliştirme öncesi somutlaştırılır; ürün kararlarının belgelendiği bu değişiklik tek başına yeni kodlama veya test oturumuna izin vermez.
