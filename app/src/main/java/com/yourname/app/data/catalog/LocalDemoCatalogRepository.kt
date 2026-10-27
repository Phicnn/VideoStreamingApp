package com.yourname.app.data.catalog

import java.util.Collections

class LocalDemoCatalogRepository : CatalogRepository {
    override fun getItems(): List<CatalogItem> = items

    override fun findById(id: String): CatalogItem? = items.firstOrNull { it.id == id }

    companion object {
        private val items = Collections.unmodifiableList(listOf(
            CatalogItem("film-aurora", "Aurora Yolculuğu", CatalogType.MOVIE, 2024, "Bilim kurgu", "Genç bir haritacı, gökyüzündeki ışıkların izini sürerken unutulmuş bir gözlemevine ulaşır.", durationMinutes = 108),
            CatalogItem("series-coast", "Kıyıdaki Ev", CatalogType.SERIES, 2023, "Dram", "Üç kardeş, küçük bir kıyı kasabasında aile evini yeniden açmak için bir araya gelir.", seasonCount = 2),
            CatalogItem("film-last-train", "Son Tren", CatalogType.MOVIE, 2022, "Gizem", "Gece trenindeki yolcular, sahipsiz bir defterin ardındaki hikâyeyi birlikte çözmeye çalışır.", durationMinutes = 96),
            CatalogItem("series-atlas", "Kayıp Atlas", CatalogType.SERIES, 2024, "Macera", "Bir arşivci ve gezgin, şehirlerin unutulmuş yollarını gösteren atlasın sayfalarını arar.", seasonCount = 1),
            CatalogItem("film-garden", "Sessiz Bahçe", CatalogType.MOVIE, 2021, "Dram", "Emekli bir öğretmen, komşularıyla kurduğu bahçede beklenmedik dostluklar bulur.", durationMinutes = 102),
            CatalogItem("series-station", "İstasyon 7", CatalogType.SERIES, 2025, "Bilim kurgu", "Uzak bir araştırma istasyonunun ekibi, her sabah değişen bir sinyalin kaynağını araştırır.", seasonCount = 3),
            CatalogItem("film-summer", "Bir Yaz Daha", CatalogType.MOVIE, 2023, "Komedi", "Eski okul arkadaşları, yarım kalan bir yaz festivalini yıllar sonra tamamlamaya karar verir.", durationMinutes = 94),
            CatalogItem("series-workshop", "Küçük Atölye", CatalogType.SERIES, 2022, "Komedi", "Mahalledeki tamir atölyesi, her gün farklı bir eşya ve yeni bir hikâyeyle canlanır.", seasonCount = 2),
            CatalogItem("film-mountain", "Dağın Ötesi", CatalogType.MOVIE, 2025, "Macera", "İki kardeş, büyükannelerinin anlattığı patikayı bulmak için ilk dağ yolculuklarına çıkar.", durationMinutes = 112),
            CatalogItem("series-radio", "Gece Radyosu", CatalogType.SERIES, 2024, "Gizem", "Yerel bir radyo sunucusu, dinleyicilerden gelen eski kayıtların ortak sırrını keşfeder.", seasonCount = 1),
            CatalogItem("film-blue", "Mavi Pencere", CatalogType.MOVIE, 2020, "Dram", "Yeni bir şehre taşınan ressam, karşı apartmandaki pencerenin manzarasında ilham bulur.", durationMinutes = 99),
            CatalogItem("series-orbit", "Yeni Yörünge", CatalogType.SERIES, 2025, "Bilim kurgu", "Bir eğitim gemisindeki öğrenciler, ilk bağımsız görevlerinde birlikte karar vermeyi öğrenir.", seasonCount = 2)
        ))
    }
}
