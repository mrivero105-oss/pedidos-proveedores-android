package com.pedidos.proveedores.domain.parser

import com.pedidos.proveedores.domain.images.NormalizedLogoBox
import com.pedidos.proveedores.domain.model.ModoIvaCatalogo
import com.pedidos.proveedores.domain.model.MonedaCatalogo
import com.pedidos.proveedores.domain.model.ProductoImportado
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class GeminiCatalogBatchDto(
  val monedaCatalogo: String? = null,
  val modoIva: String? = null,
  val tasaReferenciaBs: Double? = null,
  val productos: List<GeminiProductDto> = emptyList(),
)

@Serializable
internal data class GeminiProductDto(
  val codigo: String? = null,
  val nombre: String = "",
  val unidad: String? = null,
  val precio: Double? = null,
  val precioTexto: String? = null,
  val categoria: String? = null,
  val pagina: Int? = null,
  val unidadesPorEmpaque: Double? = null,
  val esGravado: Boolean? = null,
  val foto_box_2d: List<Int>? = null,
)

data class ParsedGeminiProductMeta(
  val unidadesPorEmpaque: Double? = null,
  val esGravado: Boolean? = null,
  val fotoBox2d: NormalizedLogoBox? = null,
)

data class ParsedGeminiBatch(
  val productos: List<ProductoImportado>,
  val metadataByTempId: Map<Int, ParsedGeminiProductMeta> = emptyMap(),
  val monedaCatalogo: MonedaCatalogo? = null,
  val modoIva: ModoIvaCatalogo? = null,
  val tasaReferenciaBs: Double? = null,
)

/**
 * Parsea la respuesta JSON estructurada devuelta por Gemini Vision API en una lista limpia
 * de ProductoImportado más metadatos de moneda, IVA, empaque y recorte `foto_box_2d`.
 */
object GeminiResponseParser {

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
  }

  fun parseProductsJson(
    rawModelText: String,
    defaultPage: Int? = null,
    startTempId: Int = 1,
  ): List<ProductoImportado> {
    return parseBatchJson(rawModelText, defaultPage, startTempId).productos
  }

  fun parseBatchJson(
    rawModelText: String,
    defaultPage: Int? = null,
    startTempId: Int = 1,
  ): ParsedGeminiBatch {
    val cleanedJson = stripMarkdownCodeFences(rawModelText).trim()
    if (cleanedJson.isEmpty()) return ParsedGeminiBatch(emptyList())

    val batchDto = runCatching {
      json.decodeFromString<GeminiCatalogBatchDto>(cleanedJson)
    }.getOrNull()

    val itemsDto: List<GeminiProductDto> = batchDto?.productos ?: runCatching {
      json.decodeFromString<List<GeminiProductDto>>(cleanedJson)
    }.getOrDefault(emptyList())

    val detectedMoneda = when (batchDto?.monedaCatalogo.orEmpty().trim().uppercase()) {
      "VES", "BS", "BS.", "BSS" -> MonedaCatalogo.VES
      "USD", "$", "REF" -> MonedaCatalogo.USD
      else -> null
    }
    val detectedIva = when (batchDto?.modoIva.orEmpty().trim().uppercase()) {
      "SOLO_GRAVADOS" -> ModoIvaCatalogo.SOLO_GRAVADOS
      "TODO_CATALOGO", "MAS_IVA" -> ModoIvaCatalogo.TODO_CATALOGO
      "INCLUIDO" -> ModoIvaCatalogo.INCLUIDO
      else -> null
    }
    val detectedRate = batchDto?.tasaReferenciaBs?.takeIf { it > 0.0 && it.isFinite() }

    var nextId = startTempId
    val result = mutableListOf<ProductoImportado>()
    val metaMap = mutableMapOf<Int, ParsedGeminiProductMeta>()
    val seen = mutableSetOf<String>()

    for (dto in itemsDto) {
      val name = dto.nombre.replace(Regex("\\s+"), " ").trim()
      if (name.length < 2) continue

      val rawCode = dto.codigo.orEmpty().trim()
      val cleanCode = if (rawCode.filter { it.isDigit() }.length >= 11) {
        PdfProductSheetParser.normalizeBarcode(rawCode) ?: rawCode
      } else {
        rawCode
      }

      val resolvedPrice = dto.precio?.takeIf { it >= 0.0 && it.isFinite() }
        ?: PriceParser.parse(dto.precioTexto)

      val unit = dto.unidad.orEmpty().trim().ifBlank { "u" }
      val category = dto.categoria.orEmpty().trim()
      val page = dto.pagina?.takeIf { it > 0 } ?: defaultPage

      val dedupKey = "${cleanCode.lowercase()}|${name.lowercase()}|${unit.lowercase()}"
      if (!seen.add(dedupKey)) continue

      val id = nextId++
      result.add(
        ProductoImportado(
          tempId = id,
          codigo = cleanCode,
          nombre = name,
          unidad = unit,
          precio = resolvedPrice,
          categoria = category,
          paginaPdf = page,
          seleccionado = true,
        )
      )

      val box = dto.foto_box_2d?.takeIf { it.size == 4 }?.let { coords ->
        val yMin = coords[0].coerceIn(0, 1000)
        val xMin = coords[1].coerceIn(0, 1000)
        val yMax = coords[2].coerceIn(0, 1000)
        val xMax = coords[3].coerceIn(0, 1000)
        if (yMax - yMin >= 40 && xMax - xMin >= 40) {
          NormalizedLogoBox(ymin = yMin, xmin = xMin, ymax = yMax, xmax = xMax)
        } else null
      }
      val packUnits = dto.unidadesPorEmpaque?.takeIf { it > 1.0 && it.isFinite() }
      if (box != null || packUnits != null || dto.esGravado != null) {
        metaMap[id] = ParsedGeminiProductMeta(
          unidadesPorEmpaque = packUnits,
          esGravado = dto.esGravado,
          fotoBox2d = box,
        )
      }
    }

    return ParsedGeminiBatch(
      productos = result,
      metadataByTempId = metaMap,
      monedaCatalogo = detectedMoneda,
      modoIva = detectedIva,
      tasaReferenciaBs = detectedRate,
    )
  }

  internal fun stripMarkdownCodeFences(raw: String): String {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("```")) return trimmed
    val withoutStart = trimmed.removePrefix("```json").removePrefix("```JSON").removePrefix("```").trimStart()
    return withoutStart.removeSuffix("```").trim()
  }
}
