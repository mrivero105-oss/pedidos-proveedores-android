package com.pedidos.proveedores.domain.images

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductImageSearcherTest {

  @Test
  fun cleanProductQuery_removesWholesalePackAndPriceNoise() {
    assertEquals(
      "HARINA PAN MAIZ BLANCO 1KG",
      ProductImageSearcher.cleanProductQuery("HARINA PAN MAIZ BLANCO 1KG (BULTO X 20 U)"),
    )
    assertEquals(
      "Café Amanecer Gourmet 200g",
      ProductImageSearcher.cleanProductQuery("*Café Amanecer Gourmet 200g* Caja x 12 $34.50 +IVA"),
    )
    assertEquals(
      "Atún Margarita Natural 140g",
      ProductImageSearcher.cleanProductQuery("Atún Margarita Natural 140g x 48 u - Ref. 1.25 c/u"),
    )
  }

  @Test
  fun needsIndividualPhoto_detectsNullAndGenericPdfPageThumbnails() {
    assertTrue(ProductImageSearcher.needsIndividualPhoto(null))
    assertTrue(ProductImageSearcher.needsIndividualPhoto(""))
    assertTrue(ProductImageSearcher.needsIndividualPhoto("/data/user/0/app/files/catalogos/prov_1/thumbs_cat/page_3.jpg"))
    assertFalse(ProductImageSearcher.needsIndividualPhoto("/data/user/0/app/files/catalogos/prov_1/web_thumbs/web_12345.jpg"))
    assertFalse(ProductImageSearcher.needsIndividualPhoto("/data/user/0/app/files/catalogos/prov_1/manual_thumbs/prod_99_thumb.jpg"))
  }

  @Test
  fun parseBingAsyncHtml_extractsValidThumbAndFullUrlsAndSkipsSvg() {
    val html = """
      <a class="iusc" m="{&quot;murl&quot;:&quot;https://super.com/harina.jpg&quot;,&quot;turl&quot;:&quot;https://ts3.mm.bing.net/th?id=OIP.abc&amp;pid=15.1&quot;,&quot;t&quot;:&quot;Harina Pan Blanca 1Kg&quot;}"></a>
      <a class="iusc" m="{&quot;murl&quot;:&quot;https://super.com/logo.svg&quot;,&quot;turl&quot;:&quot;https://ts3.mm.bing.net/th?id=OIP.svg&quot;,&quot;t&quot;:&quot;Logo SVG&quot;}"></a>
      <a class="iusc" m="{&quot;murl&quot;:&quot;https://super.com/harina.jpg&quot;,&quot;turl&quot;:&quot;https://ts3.mm.bing.net/th?id=OIP.dup&quot;,&quot;t&quot;:&quot;Duplicado&quot;}"></a>
      <a class="iusc" m="{&quot;murl&quot;:&quot;https://tienda.ve/cafe.webp&quot;,&quot;turl&quot;:&quot;https://ts1.mm.bing.net/th?id=OIP.xyz&amp;pid=15.1&quot;,&quot;t&quot;:&quot;Café Amanecer 200g&quot;}"></a>
    """.trimIndent()

    val parsed = ProductImageSearcher.parseBingAsyncHtml(html)
    assertEquals(2, parsed.size)
    assertEquals("Harina Pan Blanca 1Kg", parsed[0].title)
    assertEquals("https://ts3.mm.bing.net/th?id=OIP.abc&pid=15.1", parsed[0].thumbnailUrl)
    assertEquals("https://super.com/harina.jpg", parsed[0].fullImageUrl)
    assertEquals("Web", parsed[0].source)
    assertEquals("Café Amanecer 200g", parsed[1].title)
  }

  @Test
  fun parseOpenFoodFactsBarcodeJson_parsesFoundAndMissing() {
    val foundJson = """
      {
        "status": 1,
        "product": {
          "product_name": "Café Amanecer 200g",
          "brands": "Amanecer",
          "image_front_small_url": "https://images.openfoodfacts.org/small.jpg",
          "image_front_url": "https://images.openfoodfacts.org/full.jpg"
        }
      }
    """.trimIndent()
    val cand = ProductImageSearcher.parseOpenFoodFactsBarcodeJson(foundJson)
    assertNotNull(cand)
    assertEquals("Café Amanecer 200g · Amanecer", cand!!.title)
    assertEquals("https://images.openfoodfacts.org/small.jpg", cand.thumbnailUrl)
    assertEquals("https://images.openfoodfacts.org/full.jpg", cand.fullImageUrl)

    val missingJson = """{"status": 0}"""
    assertNull(ProductImageSearcher.parseOpenFoodFactsBarcodeJson(missingJson))
  }

  @Test
  fun parseOpenFoodFactsSearchJson_filtersHitsWithoutImages() {
    val json = """
      {
        "hits": [
          {
            "product_name": "Harina Pan",
            "brands": "xx:Polar",
            "image_front_small_url": "https://images.openfoodfacts.org/pan_200.jpg",
            "image_front_url": "https://images.openfoodfacts.org/pan_400.jpg"
          },
          {
            "product_name": "Sin Foto",
            "brands": ""
          }
        ]
      }
    """.trimIndent()
    val list = ProductImageSearcher.parseOpenFoodFactsSearchJson(json)
    assertEquals(1, list.size)
    assertEquals("Harina Pan · Polar", list[0].title)
    assertEquals("Catálogo OFF", list[0].source)
  }

  @Test
  fun parseWikimediaCommonsJson_extractsThumbForSvgAndFullForJpg() {
    val json = """
      {
        "query": {
          "pages": {
            "10": {
              "title": "File:Harina PAN 1kg.jpg",
              "imageinfo": [
                {
                  "thumburl": "https://thumb.wikimedia.org/pan_400.jpg",
                  "url": "https://upload.wikimedia.org/pan.jpg"
                }
              ]
            },
            "11": {
              "title": "File:Harina PAN Logo.svg",
              "imageinfo": [
                {
                  "thumburl": "https://thumb.wikimedia.org/logo_400.png",
                  "url": "https://upload.wikimedia.org/logo.svg"
                }
              ]
            }
          }
        }
      }
    """.trimIndent()
    val list = ProductImageSearcher.parseWikimediaCommonsJson(json)
    assertEquals(2, list.size)
    val jpg = list.first { it.title == "Harina PAN 1kg" }
    assertEquals("https://upload.wikimedia.org/pan.jpg", jpg.fullImageUrl)
    val svg = list.first { it.title == "Harina PAN Logo" }
    assertEquals("https://thumb.wikimedia.org/logo_400.png", svg.fullImageUrl)
  }
}
