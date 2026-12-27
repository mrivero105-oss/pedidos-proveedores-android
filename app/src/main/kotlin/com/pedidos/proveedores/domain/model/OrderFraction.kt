package com.pedidos.proveedores.domain.model

import com.pedidos.proveedores.domain.parser.PriceParser
import com.pedidos.proveedores.domain.pricing.PricingIntelligenceEngine
import kotlin.math.roundToLong

/**
 * Presentaciones / fracciones permitidas al armar un pedido a proveedor.
 */
enum class OrderFraction(
  val label: String,
  val shortLabel: String,
  val defaultUnit: String,
) {
  UNIDAD("Unidad", "Unidad", "unidad"),
  MEDIA_CAJA("Media caja", "½ Caja", "media caja"),
  PAQUETE("Paquete", "Paquete", "paquete"),
  BULTO("Bulto", "Bulto", "bulto"),
}

data class FractionPriceResolution(
  val fraction: OrderFraction,
  val unitLabel: String,
  val estimatedPrice: Double?,
  val calculationNote: String?,
  val isCatalogBaseUnit: Boolean,
)

/**
 * Calcula la etiqueta de presentación y el costo proporcional estimado al fraccionar
 * un producto del catálogo durante el armado del pedido (unidad, media caja, paquete o bulto).
 */
object OrderFractionCalculator {

  private val halfBoxRegex = Regex("""(?i)\b(media\s*caja|1/2\s*caja|½\s*caja|medio\s*bulto|1/2\s*bulto|½\s*bulto)\b""")
  private val packageRegex = Regex("""(?i)\b(paquete|paq\.?|pack|display|six\s*pack|sixpack|docena|doc\.?)\b""")
  private val bulkRegex = Regex("""(?i)\b(bulto|bto\.?|caja|cja\.?|fardo|saco|carton|cartón|paca|bandeja|gavera)\b""")

  fun detectCatalogBaseFraction(catalogUnit: String): OrderFraction {
    val clean = catalogUnit.trim()
    if (clean.isEmpty()) return OrderFraction.UNIDAD
    return when {
      halfBoxRegex.containsMatchIn(clean) -> OrderFraction.MEDIA_CAJA
      packageRegex.containsMatchIn(clean) -> OrderFraction.PAQUETE
      bulkRegex.containsMatchIn(clean) -> OrderFraction.BULTO
      (PricingIntelligenceEngine.extractPackUnitsFromUnitText(clean) ?: 1.0) > 1.0 -> OrderFraction.BULTO
      else -> OrderFraction.UNIDAD
    }
  }

  fun detectActiveFraction(effectiveUnit: String, catalogUnit: String): OrderFraction {
    val target = effectiveUnit.trim().ifBlank { catalogUnit.trim() }
    return detectCatalogBaseFraction(target)
  }

  fun detectUnitsPerPack(producto: Producto): Double? {
    val manual = producto.unidadesPorEmpaque
    if (manual != null && manual > 1.0 && manual.isFinite()) return manual

    val fromUnit = PricingIntelligenceEngine.extractPackUnitsFromUnitText(producto.unidad)
    if (fromUnit != null && fromUnit > 1.0) return fromUnit

    val baseFraction = detectCatalogBaseFraction(producto.unidad)
    if (baseFraction == OrderFraction.BULTO || baseFraction == OrderFraction.PAQUETE) {
      val fromName = PricingIntelligenceEngine.extractPackUnitsFromProductName(producto.nombre)
      if (fromName != null && fromName > 1.0) return fromName
    }
    return null
  }

  fun resolve(producto: Producto, fraction: OrderFraction): FractionPriceResolution {
    val catalogUnitClean = producto.unidad.trim().ifBlank { "u" }
    val baseFraction = detectCatalogBaseFraction(catalogUnitClean)
    val basePrice = producto.precio?.takeIf { it.isFinite() && it > 0.0 }
    val unitsPerPack = detectUnitsPerPack(producto)

    // 1. Si coincide con la presentación original del catálogo, mantener empaque y precio exactos
    if (fraction == baseFraction) {
      val unitLabel = if (fraction == OrderFraction.UNIDAD && catalogUnitClean.equals("u", ignoreCase = true)) {
        fraction.defaultUnit
      } else {
        catalogUnitClean
      }
      return FractionPriceResolution(
        fraction = fraction,
        unitLabel = unitLabel,
        estimatedPrice = basePrice,
        calculationNote = null,
        isCatalogBaseUnit = true,
      )
    }

    // 2. Fraccionamiento desde Bulto / Caja
    if (baseFraction == OrderFraction.BULTO) {
      return when (fraction) {
        OrderFraction.MEDIA_CAJA -> {
          val halfPrice = basePrice?.let { roundPrice(it / 2.0) }
          val unitLabel = if (unitsPerPack != null && unitsPerPack >= 2.0) {
            "media caja (${PriceParser.formatQuantity(unitsPerPack / 2.0)} u)"
          } else {
            OrderFraction.MEDIA_CAJA.defaultUnit
          }
          val note = basePrice?.let {
            "Auto: ${PriceParser.formatCurrency(it)} ÷ 2"
          }
          FractionPriceResolution(
            fraction = fraction,
            unitLabel = unitLabel,
            estimatedPrice = halfPrice,
            calculationNote = note,
            isCatalogBaseUnit = false,
          )
        }
        OrderFraction.UNIDAD -> {
          if (unitsPerPack != null && unitsPerPack > 1.0) {
            val unitPrice = basePrice?.let { roundPrice(it / unitsPerPack) }
            val note = basePrice?.let {
              "Auto: ${PriceParser.formatCurrency(it)} ÷ ${PriceParser.formatQuantity(unitsPerPack)} u"
            }
            FractionPriceResolution(
              fraction = fraction,
              unitLabel = OrderFraction.UNIDAD.defaultUnit,
              estimatedPrice = unitPrice,
              calculationNote = note,
              isCatalogBaseUnit = false,
            )
          } else {
            FractionPriceResolution(
              fraction = fraction,
              unitLabel = OrderFraction.UNIDAD.defaultUnit,
              estimatedPrice = null,
              calculationNote = "Catálogo en $catalogUnitClean; indica el costo por unidad si deseas incluir precio",
              isCatalogBaseUnit = false,
            )
          }
        }
        OrderFraction.PAQUETE -> FractionPriceResolution(
          fraction = fraction,
          unitLabel = OrderFraction.PAQUETE.defaultUnit,
          estimatedPrice = null,
          calculationNote = "Fraccionado a paquete; ingresa el costo por paquete si aplica",
          isCatalogBaseUnit = false,
        )
        OrderFraction.BULTO -> FractionPriceResolution(
          fraction = fraction,
          unitLabel = catalogUnitClean,
          estimatedPrice = basePrice,
          calculationNote = null,
          isCatalogBaseUnit = true,
        )
      }
    }

    // 3. Fraccionamiento desde Paquete
    if (baseFraction == OrderFraction.PAQUETE) {
      return when (fraction) {
        OrderFraction.UNIDAD -> {
          if (unitsPerPack != null && unitsPerPack > 1.0) {
            val unitPrice = basePrice?.let { roundPrice(it / unitsPerPack) }
            val note = basePrice?.let {
              "Auto: ${PriceParser.formatCurrency(it)} ÷ ${PriceParser.formatQuantity(unitsPerPack)} u"
            }
            FractionPriceResolution(
              fraction = fraction,
              unitLabel = OrderFraction.UNIDAD.defaultUnit,
              estimatedPrice = unitPrice,
              calculationNote = note,
              isCatalogBaseUnit = false,
            )
          } else {
            FractionPriceResolution(
              fraction = fraction,
              unitLabel = OrderFraction.UNIDAD.defaultUnit,
              estimatedPrice = null,
              calculationNote = "Catálogo en $catalogUnitClean; indica el costo por unidad si aplica",
              isCatalogBaseUnit = false,
            )
          }
        }
        OrderFraction.MEDIA_CAJA, OrderFraction.BULTO -> FractionPriceResolution(
          fraction = fraction,
          unitLabel = fraction.defaultUnit,
          estimatedPrice = null,
          calculationNote = "Catálogo en $catalogUnitClean; ajusta el costo por ${fraction.label.lowercase()}",
          isCatalogBaseUnit = false,
        )
        OrderFraction.PAQUETE -> FractionPriceResolution(
          fraction = fraction,
          unitLabel = catalogUnitClean,
          estimatedPrice = basePrice,
          calculationNote = null,
          isCatalogBaseUnit = true,
        )
      }
    }

    // 4. Escalamiento desde Unidad (catálogo en u / unidad)
    if (baseFraction == OrderFraction.UNIDAD) {
      return when (fraction) {
        OrderFraction.BULTO -> {
          if (unitsPerPack != null && unitsPerPack > 1.0) {
            val packPrice = basePrice?.let { roundPrice(it * unitsPerPack) }
            val note = basePrice?.let {
              "Auto: ${PriceParser.formatCurrency(it)} × ${PriceParser.formatQuantity(unitsPerPack)} u"
            }
            FractionPriceResolution(
              fraction = fraction,
              unitLabel = "bulto x ${PriceParser.formatQuantity(unitsPerPack)}",
              estimatedPrice = packPrice,
              calculationNote = note,
              isCatalogBaseUnit = false,
            )
          } else {
            FractionPriceResolution(
              fraction = fraction,
              unitLabel = OrderFraction.BULTO.defaultUnit,
              estimatedPrice = null,
              calculationNote = "Catálogo por unidad; ajusta el costo por bulto si deseas incluir precio",
              isCatalogBaseUnit = false,
            )
          }
        }
        OrderFraction.MEDIA_CAJA -> {
          if (unitsPerPack != null && unitsPerPack >= 2.0) {
            val halfUnits = unitsPerPack / 2.0
            val halfPrice = basePrice?.let { roundPrice(it * halfUnits) }
            val note = basePrice?.let {
              "Auto: ${PriceParser.formatCurrency(it)} × ${PriceParser.formatQuantity(halfUnits)} u"
            }
            FractionPriceResolution(
              fraction = fraction,
              unitLabel = "media caja (${PriceParser.formatQuantity(halfUnits)} u)",
              estimatedPrice = halfPrice,
              calculationNote = note,
              isCatalogBaseUnit = false,
            )
          } else {
            FractionPriceResolution(
              fraction = fraction,
              unitLabel = OrderFraction.MEDIA_CAJA.defaultUnit,
              estimatedPrice = null,
              calculationNote = "Catálogo por unidad; ajusta el costo por media caja si aplica",
              isCatalogBaseUnit = false,
            )
          }
        }
        OrderFraction.PAQUETE -> FractionPriceResolution(
          fraction = fraction,
          unitLabel = OrderFraction.PAQUETE.defaultUnit,
          estimatedPrice = null,
          calculationNote = "Catálogo por unidad; ajusta el costo por paquete si aplica",
          isCatalogBaseUnit = false,
        )
        OrderFraction.UNIDAD -> FractionPriceResolution(
          fraction = fraction,
          unitLabel = OrderFraction.UNIDAD.defaultUnit,
          estimatedPrice = basePrice,
          calculationNote = null,
          isCatalogBaseUnit = true,
        )
      }
    }

    // 5. Fallback general (ej. catálogo ya estaba en Media caja)
    return FractionPriceResolution(
      fraction = fraction,
      unitLabel = fraction.defaultUnit,
      estimatedPrice = when {
        baseFraction == OrderFraction.MEDIA_CAJA && fraction == OrderFraction.BULTO ->
          basePrice?.let { roundPrice(it * 2.0) }
        else -> null
      },
      calculationNote = if (baseFraction == OrderFraction.MEDIA_CAJA && fraction == OrderFraction.BULTO && basePrice != null) {
        "Auto: ${PriceParser.formatCurrency(basePrice)} × 2"
      } else {
        "Ajusta el costo para ${fraction.label.lowercase()} si aplica"
      },
      isCatalogBaseUnit = false,
    )
  }

  private fun roundPrice(value: Double): Double {
    return (value * 100.0).roundToLong() / 100.0
  }
}
