package com.yourname.app.data.catalog

interface CatalogRepository {
    fun getItems(): List<CatalogItem>
    fun findById(id: String): CatalogItem?
}
