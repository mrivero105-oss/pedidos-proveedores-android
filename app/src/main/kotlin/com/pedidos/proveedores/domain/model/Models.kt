package com.pedidos.proveedores.domain.model

enum class CatalogoFormato(val etiqueta: String, val extension: String) {
  PDF("PDF", "pdf"),
  XLSX("Excel", "xlsx"),
  CSV("CSV", "csv"),
  IMAGEN("Imágenes", "jpg"),
  TEXTO("Texto WhatsApp", "txt"),
}

enum class ModoImportacionCatalogo(val etiqueta: String, val descripcion: String) {
  ACTUALIZAR_Y_AGREGAR(
    "Actualizar precios y agregar nuevos",
    "Actualiza el costo de productos existentes sin duplicar ni borrar los demás del proveedor",
  ),
  REEMPLAZAR_TODO(
    "Reemplazar todo el catálogo",
    "Sustituye la lista completa de productos de este proveedor (conservando vínculos e historial)",
  ),
}

data class CatalogImportSaveResult(
  val catalogoId: Long,
  val updatedCount: Int,
  val insertedCount: Int,
  val unlinkedCount: Int,
)

enum class MonedaCatalogo(val codigo: String, val etiqueta: String, val simbolo: String) {
  USD("USD", "USD ($)", "$"),
  VES("VES", "Bolívares (Bs.)", "Bs.");

  companion object {
    fun fromDb(value: String?): MonedaCatalogo =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) || it.codigo.equals(value, ignoreCase = true) } ?: USD
  }
}

enum class ModoIvaCatalogo(val etiqueta: String, val etiquetaCorta: String, val descripcion: String) {
  INCLUIDO("IVA incluido", "IVA inc.", "Los precios del catálogo ya son finales"),
  SOLO_GRAVADOS("+IVA solo gravados (G)", "+IVA (G)", "Suma IVA solo a productos gravados (G) y deja exentos en 0%"),
  TODO_CATALOGO("+IVA a todo el catálogo", "+IVA todo", "Suma IVA a todos los productos de este catálogo");

  companion object {
    fun fromDb(value: String?): ModoIvaCatalogo =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: INCLUIDO
  }
}

enum class PedidoEstado(val etiqueta: String) {
  BORRADOR("Borrador"),
  ENVIADO("Enviado"),
  RECIBIDO("Recibido");

  companion object {
    fun fromDb(value: String): PedidoEstado =
      entries.firstOrNull { it.name == value } ?: BORRADOR
  }
}

enum class EstadoPagoPedido(val etiqueta: String) {
  PENDIENTE("Pendiente"),
  ABONADO("Abonado"),
  PAGADO("Pagado");

  companion object {
    fun fromDb(value: String?): EstadoPagoPedido =
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PENDIENTE
  }
}

data class Proveedor(
  val id: Long = 0L,
  val nombre: String,
  val telefonoWhatsApp: String = "",
  val notas: String = "",
  val creadoEn: Long = System.currentTimeMillis(),
  val pedidoMinimoUsd: Double? = null,
  val pedidoMinimoBultos: Int? = null,
  val diasPedido: String = "",
  val diasDespacho: String = "",
  val diasCredito: Int = 0,
  val logoRuta: String? = null,
) {
  fun diasPedidoSet(): Set<Int> = parseDaysCsv(diasPedido)
  fun diasDespachoSet(): Set<Int> = parseDaysCsv(diasDespacho)
  fun tocaPedirEnDia(dayOfWeek1to7: Int): Boolean = dayOfWeek1to7 in diasPedidoSet()
  fun tieneCondicionesComerciales(): Boolean =
    (pedidoMinimoUsd != null && pedidoMinimoUsd > 0.0) ||
      (pedidoMinimoBultos != null && pedidoMinimoBultos > 0) ||
      diasPedido.isNotBlank() ||
      diasDespacho.isNotBlank() ||
      diasCredito > 0

  companion object {
    val DAY_SHORT_LABELS = listOf(
      1 to "Lun",
      2 to "Mar",
      3 to "Mié",
      4 to "Jue",
      5 to "Vie",
      6 to "Sáb",
      7 to "Dom",
    )

    fun parseDaysCsv(csv: String): Set<Int> =
      csv.split(',').mapNotNull { it.trim().toIntOrNull()?.takeIf { d -> d in 1..7 } }.toSet()

    fun formatDaysCsv(days: Set<Int>): String =
      days.filter { it in 1..7 }.sorted().joinToString(",")

    fun formatDaysReadable(csv: String): String {
      val set = parseDaysCsv(csv)
      if (set.isEmpty()) return ""
      val map = DAY_SHORT_LABELS.toMap()
      return set.sorted().mapNotNull { map[it] }.joinToString(", ")
    }
  }
}

enum class StockAlertLevel(val etiqueta: String) {
  AGOTADO("Agotado"),
  POR_AGOTARSE("Por agotarse"),
  SALUDABLE("Con stock"),
}

fun classifyStockAlert(
  stock: Double?,
  minStock: Double? = null,
  globalThreshold: Double = 5.0,
): StockAlertLevel? {
  if (stock == null) return null
  if (stock <= 0.0) return StockAlertLevel.AGOTADO
  val effectiveMin = maxOf(globalThreshold, minStock ?: globalThreshold)
  return if (stock <= effectiveMin) StockAlertLevel.POR_AGOTARSE else StockAlertLevel.SALUDABLE
}

data class ProveedorResumen(
  val proveedor: Proveedor,
  val cantidadProductos: Int,
  val cantidadCatalogos: Int,
  val ultimoCatalogoEn: Long?,
  val productosBajoStock: Int = 0,
  val productosAgotados: Int = 0,
  val productosPorAgotarse: Int = 0,
  val pedidosPendientesPago: Int = 0,
  val montoPendientePago: Double = 0.0,
  val tienePagosVencidos: Boolean = false,
)

data class HabitualOrderSuggestion(
  val productoId: Long,
  val nombre: String,
  val unidad: String,
  val vecesPedido: Int,
  val cantidadPromedio: Double,
  val ultimaCantidad: Double,
  val stockActualPos: Double?,
  val cantidadSugerida: Double,
)

data class CatalogoArchivo(
  val id: Long = 0L,
  val proveedorId: Long,
  val nombreArchivo: String,
  val formato: CatalogoFormato,
  val rutaLocal: String,
  val productosImportados: Int,
  val importadoEn: Long = System.currentTimeMillis(),
  val moneda: MonedaCatalogo = MonedaCatalogo.USD,
  val tasaFijaBs: Double? = null,
  val modoIva: ModoIvaCatalogo = ModoIvaCatalogo.INCLUIDO,
  val porcentajeIva: Double = 16.0,
)

data class Producto(
  val id: Long = 0L,
  val proveedorId: Long,
  val catalogoId: Long? = null,
  val codigo: String = "",
  val nombre: String,
  val unidad: String = "u",
  val precio: Double? = null,
  val categoria: String = "",
  val imagenRuta: String? = null,
  val paginaPdf: Int? = null,
  val stockPos: Double? = null,
  val precioVentaPos: Double? = null,
  val isaacPosId: String? = null,
  val unidadesPorEmpaque: Double? = null,
  val esGravado: Boolean? = null,
)

data class HistorialPrecio(
  val id: Long = 0L,
  val proveedorId: Long,
  val productoId: Long? = null,
  val isaacPosId: String? = null,
  val catalogoId: Long? = null,
  val nombreProducto: String,
  val unidad: String = "u",
  val precioOriginal: Double,
  val moneda: MonedaCatalogo = MonedaCatalogo.USD,
  val tasaUsadaBs: Double? = null,
  val costoUnitarioUsd: Double,
  val registradoEn: Long = System.currentTimeMillis(),
)

data class IsaacPosProducto(
  val productoId: String,
  val sucursalId: String = "principal",
  val codigoBarra: String = "",
  val nombre: String,
  val categoria: String = "",
  val precioVenta: Double? = null,
  val stockActual: Double = 0.0,
  val proveedorNombreRemoto: String = "",
  val proveedorTelefonoRemoto: String = "",
  val unidadPedido: String = "u",
  val costoUnitario: Double? = null,
  val stockMinimo: Double = 5.0,
  val sincronizadoEn: Long = System.currentTimeMillis(),
) {
  val esBajoStock: Boolean
    get() = stockActual <= stockMinimo
}

data class ProductoImportado(
  val tempId: Int,
  val codigo: String = "",
  val nombre: String,
  val unidad: String = "u",
  val precio: Double? = null,
  val categoria: String = "",
  val imagenRuta: String? = null,
  val paginaPdf: Int? = null,
  val seleccionado: Boolean = true,
)

data class ResultadoImportacion(
  val formato: CatalogoFormato,
  val nombreArchivo: String,
  val rutaLocal: String,
  val rutasImagenesFuente: List<String> = emptyList(),
  val productos: List<ProductoImportado>,
  val advertencia: String? = null,
  val metodoExtraccion: String = "Local (offline)",
  val monedaSugerida: MonedaCatalogo? = null,
  val modoIvaSugerido: ModoIvaCatalogo? = null,
  val textoOriginal: String? = null,
  val logoCandidatoRuta: String? = null,
)

data class PedidoItem(
  val id: Long = 0L,
  val pedidoId: Long = 0L,
  val productoId: Long? = null,
  val codigo: String = "",
  val nombre: String,
  val unidad: String = "u",
  val precioUnitario: Double? = null,
  val cantidad: Double,
  val cantidadRecibida: Double? = null,
  val costoFacturado: Double? = null,
) {
  val subtotal: Double?
    get() = precioUnitario?.let { it * cantidad }

  val costoRealEfectivo: Double?
    get() = costoFacturado ?: precioUnitario

  val subtotalRecibido: Double?
    get() {
      val qty = cantidadRecibida ?: return null
      return costoRealEfectivo?.let { it * qty }
    }

  val diferenciaCantidad: Double?
    get() = cantidadRecibida?.let { it - cantidad }

  val diferenciaCostoUnitario: Double?
    get() {
      val fact = costoFacturado ?: return null
      val orig = precioUnitario ?: return null
      return fact - orig
    }

  val diferenciaSubtotal: Double?
    get() {
      val rec = subtotalRecibido ?: return null
      val orig = subtotal ?: return null
      return rec - orig
    }

  val tieneDiscrepanciaEntrega: Boolean
    get() {
      val recQty = cantidadRecibida ?: return false
      val qtyDiff = kotlin.math.abs(recQty - cantidad) > 0.0001
      val costDiff = costoFacturado != null && precioUnitario != null &&
        kotlin.math.abs(costoFacturado - precioUnitario) > 0.009
      return qtyDiff || costDiff
    }
}

data class RecepcionItemInput(
  val pedidoItemId: Long,
  val productoId: Long? = null,
  val cantidadRecibida: Double,
  val costoFacturado: Double? = null,
)

data class PedidoPago(
  val id: Long = 0L,
  val pedidoId: Long,
  val monto: Double,
  val moneda: MonedaCatalogo = MonedaCatalogo.USD,
  val tasaBcv: Double? = null,
  val metodo: String = "Transferencia",
  val referencia: String = "",
  val comprobanteRuta: String? = null,
  val registradoEn: Long = System.currentTimeMillis(),
  val notas: String = "",
) {
  /**
   * Convierte el abono a la moneda base del pedido para acumular correctamente cuando
   * un pedido en USD recibe un abono en Bolívares (usando la tasa BCV registrada en ese pago).
   */
  fun montoEnMonedaPedido(monedaPedido: MonedaCatalogo): Double {
    if (moneda == monedaPedido) return monto
    val rate = tasaBcv?.takeIf { it > 0.0 && it.isFinite() } ?: return monto
    return if (monedaPedido == MonedaCatalogo.USD && moneda == MonedaCatalogo.VES) {
      monto / rate
    } else if (monedaPedido == MonedaCatalogo.VES && moneda == MonedaCatalogo.USD) {
      monto * rate
    } else {
      monto
    }
  }
}

data class InvoiceAuditLine(
  val codigo: String = "",
  val nombre: String,
  val cantidadFacturada: Double? = null,
  val costoUnitarioFacturado: Double? = null,
  val subtotalFacturado: Double? = null,
)

data class InvoiceAuditResult(
  val numeroFactura: String = "",
  val monedaDetectada: MonedaCatalogo? = null,
  val subtotal: Double? = null,
  val iva: Double? = null,
  val totalFactura: Double? = null,
  val lineas: List<InvoiceAuditLine> = emptyList(),
  val fuente: String = "IA Gemini",
  val advertencia: String? = null,
)

data class SyncHeartbeat(
  val source: String = "pc",
  val status: String = "ok",
  val lastRunAtMillis: Long = 0L,
  val productsSynced: Int = 0,
  val suppliersSynced: Int = 0,
  val message: String = "",
)

data class Pedido(
  val id: Long = 0L,
  val proveedorId: Long,
  val proveedorNombre: String,
  val proveedorTelefono: String = "",
  val estado: PedidoEstado = PedidoEstado.BORRADOR,
  val notas: String = "",
  val incluirPrecios: Boolean = false,
  val creadoEn: Long = System.currentTimeMillis(),
  val enviadoEn: Long? = null,
  val numeroOc: String = "",
  val estadoPago: EstadoPagoPedido = EstadoPagoPedido.PENDIENTE,
  val montoPagado: Double = 0.0,
  val fechaVencimiento: Long? = null,
  val recibidoEn: Long? = null,
  val notasRecepcion: String = "",
  val moneda: MonedaCatalogo = MonedaCatalogo.USD,
  val tasaAplicadaBs: Double? = null,
  val items: List<PedidoItem> = emptyList(),
  val pagos: List<PedidoPago> = emptyList(),
) {
  val simboloMoneda: String
    get() = if (moneda == MonedaCatalogo.VES) "Bs. " else "$"

  val totalEfectivo: Double?
    get() = totalRecibido ?: totalEstimado
  val totalCantidad: Double
    get() = items.sumOf { it.cantidad }

  val totalEstimado: Double?
    get() {
      val conPrecio = items.mapNotNull { it.subtotal }
      return if (conPrecio.isEmpty()) null else conPrecio.sum()
    }

  val tieneRecepcionRegistrada: Boolean
    get() = recibidoEn != null || items.any { it.cantidadRecibida != null }

  val totalCantidadRecibida: Double?
    get() = if (!tieneRecepcionRegistrada) null else items.sumOf { it.cantidadRecibida ?: 0.0 }

  val totalRecibido: Double?
    get() {
      if (!tieneRecepcionRegistrada) return null
      val conPrecio = items.mapNotNull { it.subtotalRecibido }
      return if (conPrecio.isEmpty()) null else conPrecio.sum()
    }

  val diferenciaTotalEntrega: Double?
    get() {
      val rec = totalRecibido ?: return null
      val ped = totalEstimado ?: return null
      return rec - ped
    }

  val cantidadDiscrepanciasEntrega: Int
    get() = items.count { it.tieneDiscrepanciaEntrega }

  val itemsFaltantesCount: Int
    get() = items.count {
      val d = it.diferenciaCantidad
      d != null && d < -0.0001
    }

  val itemsConAlzaCostoCount: Int
    get() = items.count {
      val d = it.diferenciaCostoUnitario
      d != null && d > 0.009
    }

  val saldoPendiente: Double
    get() {
      if (estadoPago == EstadoPagoPedido.PAGADO) return 0.0
      val total = totalRecibido ?: totalEstimado ?: return 0.0
      return (total - montoPagado).coerceAtLeast(0.0)
    }

  fun estaVencido(nowMillis: Long = System.currentTimeMillis()): Boolean {
    if (estado == PedidoEstado.BORRADOR || estadoPago == EstadoPagoPedido.PAGADO) return false
    val due = fechaVencimiento ?: return false
    return due < nowMillis
  }
}
