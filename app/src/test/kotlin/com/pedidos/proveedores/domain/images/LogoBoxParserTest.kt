package com.pedidos.proveedores.domain.images

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogoBoxParserTest {

  @Test
  fun parseGeminiLogoResponseExtractsValidBoxAndCleansMarkdownFences() {
    val raw = """
      ```json
      {"found": true, "box_2d": [40, 120, 210, 520]}
      ```
    """.trimIndent()
    val box = LogoBoxParser.parseGeminiLogoResponse(raw)
    assertNotNull(box)
    assertEquals(40, box!!.ymin)
    assertEquals(120, box.xmin)
    assertEquals(210, box.ymax)
    assertEquals(520, box.xmax)

    val rect = box.toPixelRect(imageWidth = 1000, imageHeight = 1500, paddingFraction = 0.05f)
    assertTrue(rect.left in 90..120)
    assertTrue(rect.top in 45..65)
    assertTrue(rect.right in 520..550)
    assertTrue(rect.bottom in 315..335)
  }

  @Test
  fun parseGeminiLogoResponseRejectsNotFoundTinyOrFullPageBoxes() {
    assertNull(LogoBoxParser.parseGeminiLogoResponse("""{"found": false, "box_2d": []}"""))
    assertNull(LogoBoxParser.parseGeminiLogoResponse("""{"found": true, "box_2d": [10, 10, 25, 25]}"""))
    assertNull(LogoBoxParser.parseGeminiLogoResponse("""{"found": true, "box_2d": [0, 0, 990, 990]}"""))
    assertNull(LogoBoxParser.parseGeminiLogoResponse("not json at all"))
  }

  @Test
  fun embeddedImageScorerPrefersPageOneLogoOverDecorationsAndFullPageScans() {
    val idealPage1Logo = LogoBoxParser.scoreEmbeddedImageCandidate(width = 360, height = 180, pageIndex0Based = 0)
    val page2Logo = LogoBoxParser.scoreEmbeddedImageCandidate(width = 360, height = 180, pageIndex0Based = 1)
    val tinyIcon = LogoBoxParser.scoreEmbeddedImageCandidate(width = 24, height = 24, pageIndex0Based = 0)
    val thinDivider = LogoBoxParser.scoreEmbeddedImageCandidate(width = 900, height = 30, pageIndex0Based = 0)
    val fullPageScan = LogoBoxParser.scoreEmbeddedImageCandidate(width = 2200, height = 3100, pageIndex0Based = 0)

    assertTrue(idealPage1Logo > page2Logo)
    assertTrue(page2Logo > 0.0)
    assertTrue(tinyIcon < 0.0)
    assertTrue(thinDivider < 0.0)
    assertTrue(fullPageScan < 0.0)
  }
}
