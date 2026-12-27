package com.pedidos.proveedores.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class PedidosDbHelper(context: Context) : SQLiteOpenHelper(
  context,
  DATABASE_NAME,
  null,
  DATABASE_VERSION,
) {

  override fun onConfigure(db: SQLiteDatabase) {
    super.onConfigure(db)
    db.setForeignKeyConstraintsEnabled(true)
    db.enableWriteAheadLogging()
    // Ajustes SQLite de alto rendimiento seguros con WAL (API 26–36)
    runCatching { db.rawQuery("PRAGMA synchronous = NORMAL", null).use { it.moveToFirst() } }
    runCatching { db.rawQuery("PRAGMA temp_store = MEMORY", null).use { it.moveToFirst() } }
    runCatching { db.rawQuery("PRAGMA busy_timeout = 5000", null).use { it.moveToFirst() } }
    runCatching { db.rawQuery("PRAGMA cache_size = -4000", null).use { it.moveToFirst() } }
  }

  override fun onOpen(db: SQLiteDatabase) {
    super.onOpen(db)
    if (!db.isReadOnly) {
      // Actualiza estadísticas del optimizador de consultas sin bloquear
      runCatching { db.rawQuery("PRAGMA optimize", null).use { it.moveToFirst() } }
    }
  }

  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE proveedores (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        nombre TEXT NOT NULL,
        telefono_whatsapp TEXT NOT NULL DEFAULT '',
        notas TEXT NOT NULL DEFAULT '',
        creado_en INTEGER NOT NULL,
        pedido_minimo_usd REAL,
        pedido_minimo_bultos INTEGER,
        dias_pedido TEXT NOT NULL DEFAULT '',
        dias_despacho TEXT NOT NULL DEFAULT '',
        dias_credito INTEGER NOT NULL DEFAULT 0,
        logo_ruta TEXT
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE catalogos (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        proveedor_id INTEGER NOT NULL,
        nombre_archivo TEXT NOT NULL,
        formato TEXT NOT NULL,
        ruta_local TEXT NOT NULL,
        productos_importados INTEGER NOT NULL DEFAULT 0,
        importado_en INTEGER NOT NULL,
        moneda TEXT NOT NULL DEFAULT 'USD',
        tasa_fija_bs REAL,
        modo_iva TEXT NOT NULL DEFAULT 'INCLUIDO',
        porcentaje_iva REAL NOT NULL DEFAULT 16.0,
        FOREIGN KEY (proveedor_id) REFERENCES proveedores(id) ON DELETE CASCADE
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE productos (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        proveedor_id INTEGER NOT NULL,
        catalogo_id INTEGER,
        codigo TEXT NOT NULL DEFAULT '',
        nombre TEXT NOT NULL,
        unidad TEXT NOT NULL DEFAULT 'u',
        precio REAL,
        categoria TEXT NOT NULL DEFAULT '',
        imagen_ruta TEXT,
        pagina_pdf INTEGER,
        stock_pos REAL,
        precio_venta_pos REAL,
        isaac_pos_id TEXT,
        unidades_por_empaque REAL,
        es_gravado INTEGER,
        FOREIGN KEY (proveedor_id) REFERENCES proveedores(id) ON DELETE CASCADE,
        FOREIGN KEY (catalogo_id) REFERENCES catalogos(id) ON DELETE SET NULL
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE pedidos (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        proveedor_id INTEGER NOT NULL,
        proveedor_nombre TEXT NOT NULL,
        proveedor_telefono TEXT NOT NULL DEFAULT '',
        estado TEXT NOT NULL,
        notas TEXT NOT NULL DEFAULT '',
        incluir_precios INTEGER NOT NULL DEFAULT 1,
        creado_en INTEGER NOT NULL,
        enviado_en INTEGER,
        numero_oc TEXT NOT NULL DEFAULT '',
        estado_pago TEXT NOT NULL DEFAULT 'PENDIENTE',
        monto_pagado REAL NOT NULL DEFAULT 0.0,
        fecha_vencimiento INTEGER,
        recibido_en INTEGER,
        notas_recepcion TEXT NOT NULL DEFAULT '',
        moneda TEXT NOT NULL DEFAULT 'USD',
        tasa_aplicada_bs REAL,
        FOREIGN KEY (proveedor_id) REFERENCES proveedores(id) ON DELETE CASCADE
      )
      """.trimIndent()
    )

    db.execSQL(
      """
      CREATE TABLE pedido_items (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        pedido_id INTEGER NOT NULL,
        producto_id INTEGER,
        codigo TEXT NOT NULL DEFAULT '',
        nombre TEXT NOT NULL,
        unidad TEXT NOT NULL DEFAULT 'u',
        precio_unitario REAL,
        cantidad REAL NOT NULL CHECK (cantidad > 0),
        cantidad_recibida REAL,
        costo_facturado REAL,
        FOREIGN KEY (pedido_id) REFERENCES pedidos(id) ON DELETE CASCADE,
        FOREIGN KEY (producto_id) REFERENCES productos(id) ON DELETE SET NULL
      )
      """.trimIndent()
    )

    createIsaacPosCacheTable(db)
    createPriceHistoryTable(db)
    createOrderDraftTable(db)
    createCoreIndexes(db)
    createV6PerformanceObjects(db, rebuildFts = false)
    createV7DeliveryComparisonObjects(db)
    createV9IntegrityObjects(db)
    createV10MultiDraftAndPaymentsObjects(db)
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    if (oldVersion < 2) {
      db.execSQL("ALTER TABLE productos ADD COLUMN imagen_ruta TEXT")
      db.execSQL("ALTER TABLE productos ADD COLUMN pagina_pdf INTEGER")
    }
    if (oldVersion < 3) {
      db.execSQL("ALTER TABLE productos ADD COLUMN stock_pos REAL")
      db.execSQL("ALTER TABLE productos ADD COLUMN precio_venta_pos REAL")
      db.execSQL("ALTER TABLE productos ADD COLUMN isaac_pos_id TEXT")
      db.execSQL("CREATE INDEX IF NOT EXISTS idx_productos_isaac_pos_id ON productos(isaac_pos_id)")
      createIsaacPosCacheTable(db)
    }
    if (oldVersion < 4) {
      db.execSQL("ALTER TABLE catalogos ADD COLUMN moneda TEXT NOT NULL DEFAULT 'USD'")
      db.execSQL("ALTER TABLE catalogos ADD COLUMN tasa_fija_bs REAL")
      db.execSQL("ALTER TABLE catalogos ADD COLUMN modo_iva TEXT NOT NULL DEFAULT 'INCLUIDO'")
      db.execSQL("ALTER TABLE catalogos ADD COLUMN porcentaje_iva REAL NOT NULL DEFAULT 16.0")
      db.execSQL("ALTER TABLE productos ADD COLUMN unidades_por_empaque REAL")
      db.execSQL("ALTER TABLE productos ADD COLUMN es_gravado INTEGER")
      createPriceHistoryTable(db)
    }
    if (oldVersion < 5) {
      createOrderDraftTable(db)
    }
    if (oldVersion < 6) {
      // Condiciones comerciales por proveedor
      db.execSQL("ALTER TABLE proveedores ADD COLUMN pedido_minimo_usd REAL")
      db.execSQL("ALTER TABLE proveedores ADD COLUMN pedido_minimo_bultos INTEGER")
      db.execSQL("ALTER TABLE proveedores ADD COLUMN dias_pedido TEXT NOT NULL DEFAULT ''")
      db.execSQL("ALTER TABLE proveedores ADD COLUMN dias_despacho TEXT NOT NULL DEFAULT ''")
      db.execSQL("ALTER TABLE proveedores ADD COLUMN dias_credito INTEGER NOT NULL DEFAULT 0")

      // Numeración de Orden de Compra y Cuentas por Pagar a proveedores
      db.execSQL("ALTER TABLE pedidos ADD COLUMN numero_oc TEXT NOT NULL DEFAULT ''")
      db.execSQL("ALTER TABLE pedidos ADD COLUMN estado_pago TEXT NOT NULL DEFAULT 'PENDIENTE'")
      db.execSQL("ALTER TABLE pedidos ADD COLUMN monto_pagado REAL NOT NULL DEFAULT 0.0")
      db.execSQL("ALTER TABLE pedidos ADD COLUMN fecha_vencimiento INTEGER")

      // SQLite Pro: FTS4 unicode61 + Triggers + Vistas SQL + Índices compuestos y parciales
      createCoreIndexes(db)
      createV6PerformanceObjects(db, rebuildFts = true)
    }
    if (oldVersion < 7) {
      // Registro y comparativa de entrega: pedido vs recibido y costo pedido vs costo facturado
      db.execSQL("ALTER TABLE pedidos ADD COLUMN recibido_en INTEGER")
      db.execSQL("ALTER TABLE pedidos ADD COLUMN notas_recepcion TEXT NOT NULL DEFAULT ''")
      db.execSQL("ALTER TABLE pedido_items ADD COLUMN cantidad_recibida REAL")
      db.execSQL("ALTER TABLE pedido_items ADD COLUMN costo_facturado REAL")
      createV7DeliveryComparisonObjects(db)
    }
    if (oldVersion < 8) {
      // Logo del proveedor extraído automáticamente de catálogos PDF / imágenes
      db.execSQL("ALTER TABLE proveedores ADD COLUMN logo_ruta TEXT")
      createProveedoresResumenView(db)
    }
    if (oldVersion < 9) {
      // Moneda y tasa aplicadas por pedido + blindaje de vistas, índices y triggers FTS4 selectivos
      db.execSQL("ALTER TABLE pedidos ADD COLUMN moneda TEXT NOT NULL DEFAULT 'USD'")
      db.execSQL("ALTER TABLE pedidos ADD COLUMN tasa_aplicada_bs REAL")
      createV9IntegrityObjects(db)
    }
    if (oldVersion < 10) {
      // Multi-borrador por proveedor + historial de abonos/pagos parciales con comprobante
      createV10MultiDraftAndPaymentsObjects(db)
      migrateLegacyDraftAndPaymentsToV10(db)
    }
  }

  private fun createCoreIndexes(db: SQLiteDatabase) {
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_catalogos_proveedor ON catalogos(proveedor_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_productos_proveedor ON productos(proveedor_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_productos_isaac_pos_id ON productos(isaac_pos_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_pedidos_proveedor ON pedidos(proveedor_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_pedido_items_pedido ON pedido_items(pedido_id)")
  }

  private fun createV6PerformanceObjects(db: SQLiteDatabase, rebuildFts: Boolean) {
    // 1. Índices compuestos y parciales (cero full-table-scans en búsquedas, filtros y joins)
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_productos_catalogo ON productos(catalogo_id) WHERE catalogo_id IS NOT NULL")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_productos_prov_nombre ON productos(proveedor_id, nombre COLLATE NOCASE)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_productos_codigo_nonempty ON productos(codigo) WHERE codigo != ''")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_productos_stock_pos ON productos(proveedor_id, stock_pos) WHERE stock_pos IS NOT NULL")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_pedidos_estado_venc ON pedidos(estado_pago, fecha_vencimiento) WHERE estado != 'BORRADOR'")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_pedido_items_prod ON pedido_items(producto_id, pedido_id) WHERE producto_id IS NOT NULL")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_hist_precios_prod_fecha ON historial_precios(producto_id, registrado_en DESC, id DESC)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_isaac_cache_barcode ON isaac_pos_cache(codigo_barra) WHERE codigo_barra != ''")

    // 2. Motor de búsqueda Full-Text FTS4 con tokenize=unicode61 (elimina acentos nativamente, 100% API 26–36)
    db.execSQL(
      """
      CREATE VIRTUAL TABLE IF NOT EXISTS productos_fts USING fts4(
        content="productos",
        nombre,
        codigo,
        unidad,
        categoria,
        tokenize=unicode61
      )
      """.trimIndent()
    )

    // 3. Triggers automáticos para mantener productos_fts sincronizado al 100% sin intervención manual
    db.execSQL("DROP TRIGGER IF EXISTS trg_productos_fts_ai")
    db.execSQL(
      """
      CREATE TRIGGER trg_productos_fts_ai AFTER INSERT ON productos BEGIN
        INSERT INTO productos_fts(docid, nombre, codigo, unidad, categoria)
        VALUES (new.id, new.nombre, new.codigo, new.unidad, new.categoria);
      END
      """.trimIndent()
    )
    db.execSQL("DROP TRIGGER IF EXISTS trg_productos_fts_ad")
    db.execSQL(
      """
      CREATE TRIGGER trg_productos_fts_ad BEFORE DELETE ON productos BEGIN
        DELETE FROM productos_fts WHERE docid = old.id;
      END
      """.trimIndent()
    )
    db.execSQL("DROP TRIGGER IF EXISTS trg_productos_fts_au")
    db.execSQL(
      """
      CREATE TRIGGER trg_productos_fts_au BEFORE UPDATE OF nombre, codigo, unidad, categoria ON productos BEGIN
        DELETE FROM productos_fts WHERE docid = old.id;
      END
      """.trimIndent()
    )
    db.execSQL("DROP TRIGGER IF EXISTS trg_productos_fts_au_after")
    db.execSQL(
      """
      CREATE TRIGGER trg_productos_fts_au_after AFTER UPDATE OF nombre, codigo, unidad, categoria ON productos BEGIN
        INSERT INTO productos_fts(docid, nombre, codigo, unidad, categoria)
        VALUES (new.id, new.nombre, new.codigo, new.unidad, new.categoria);
      END
      """.trimIndent()
    )

    if (rebuildFts) {
      db.execSQL("INSERT INTO productos_fts(productos_fts) VALUES('rebuild')")
    }

    // 4. Vistas SQL nativas (cálculos agregados en motor C de SQLite)
    createProveedoresResumenView(db)

    db.execSQL("DROP VIEW IF EXISTS v_repedido_habitual")
    db.execSQL(
      """
      CREATE VIEW v_repedido_habitual AS
      SELECT
        ped.proveedor_id AS proveedor_id,
        pi.producto_id AS producto_id,
        COUNT(DISTINCT ped.id) AS veces_pedido,
        AVG(pi.cantidad) AS cantidad_promedio,
        MAX(ped.creado_en) AS ultimo_pedido_en,
        (
          SELECT pi2.cantidad
          FROM pedido_items pi2
          INNER JOIN pedidos ped2 ON ped2.id = pi2.pedido_id
          WHERE ped2.proveedor_id = ped.proveedor_id
            AND pi2.producto_id = pi.producto_id
            AND ped2.estado IN ('ENVIADO', 'RECIBIDO')
          ORDER BY ped2.creado_en DESC, pi2.id DESC
          LIMIT 1
        ) AS ultima_cantidad
      FROM pedido_items pi
      INNER JOIN pedidos ped ON ped.id = pi.pedido_id
      WHERE ped.estado IN ('ENVIADO', 'RECIBIDO')
        AND pi.producto_id IS NOT NULL
      GROUP BY ped.proveedor_id, pi.producto_id
      """.trimIndent()
    )

    createCuentasPorPagarView(db)
  }

  private fun createCuentasPorPagarView(db: SQLiteDatabase) {
    db.execSQL("DROP VIEW IF EXISTS v_cuentas_por_pagar")
    db.execSQL(
      """
      CREATE VIEW v_cuentas_por_pagar AS
      SELECT
        ped.id AS pedido_id,
        ped.proveedor_id AS proveedor_id,
        ped.proveedor_nombre AS proveedor_nombre,
        ped.numero_oc AS numero_oc,
        ped.estado AS estado_pedido,
        ped.estado_pago AS estado_pago,
        ped.monto_pagado AS monto_pagado,
        ped.fecha_vencimiento AS fecha_vencimiento,
        ped.moneda AS moneda,
        COALESCE(
          (
            SELECT SUM(
              COALESCE(pi.costo_facturado, pi.precio_unitario, 0.0) *
              CASE WHEN ped.recibido_en IS NOT NULL THEN COALESCE(pi.cantidad_recibida, pi.cantidad) ELSE pi.cantidad END
            )
            FROM pedido_items pi
            WHERE pi.pedido_id = ped.id
          ),
          0.0
        ) AS total_pedido
      FROM pedidos ped
      WHERE ped.estado IN ('ENVIADO', 'RECIBIDO')
        AND ped.estado_pago != 'PAGADO'
      ORDER BY CASE WHEN ped.fecha_vencimiento IS NULL THEN 1 ELSE 0 END,
               ped.fecha_vencimiento ASC,
               ped.creado_en DESC
      """.trimIndent()
    )
  }

  private fun createProveedoresResumenView(db: SQLiteDatabase) {
    db.execSQL("DROP VIEW IF EXISTS v_proveedores_resumen")
    db.execSQL(
      """
      CREATE VIEW v_proveedores_resumen AS
      SELECT
        p.id,
        p.nombre,
        p.telefono_whatsapp,
        p.notas,
        p.creado_en,
        p.pedido_minimo_usd,
        p.pedido_minimo_bultos,
        p.dias_pedido,
        p.dias_despacho,
        p.dias_credito,
        p.logo_ruta,
        COALESCE((SELECT COUNT(*) FROM productos pr WHERE pr.proveedor_id = p.id), 0) AS cantidad_productos,
        COALESCE((SELECT COUNT(*) FROM catalogos c WHERE c.proveedor_id = p.id), 0) AS cantidad_catalogos,
        (SELECT MAX(c.importado_en) FROM catalogos c WHERE c.proveedor_id = p.id) AS ultimo_catalogo_en,
        COALESCE((
          SELECT COUNT(*)
          FROM pedidos ped
          WHERE ped.proveedor_id = p.id
            AND ped.estado IN ('ENVIADO', 'RECIBIDO')
            AND ped.estado_pago != 'PAGADO'
        ), 0) AS pedidos_pendientes_pago,
        COALESCE((
          SELECT SUM(
            MAX(
              0.0,
              COALESCE(
                (
                  SELECT SUM(
                    COALESCE(pi.costo_facturado, pi.precio_unitario, 0.0) *
                    CASE WHEN ped.recibido_en IS NOT NULL THEN COALESCE(pi.cantidad_recibida, pi.cantidad) ELSE pi.cantidad END
                  )
                  FROM pedido_items pi
                  WHERE pi.pedido_id = ped.id
                ),
                0.0
              ) - ped.monto_pagado
            )
          )
          FROM pedidos ped
          WHERE ped.proveedor_id = p.id
            AND ped.estado IN ('ENVIADO', 'RECIBIDO')
            AND ped.estado_pago != 'PAGADO'
        ), 0.0) AS monto_pendiente_pago
      FROM proveedores p
      ORDER BY p.nombre COLLATE NOCASE ASC
      """.trimIndent()
    )
  }

  private fun createV7DeliveryComparisonObjects(db: SQLiteDatabase) {
    db.execSQL("DROP VIEW IF EXISTS v_variacion_entregas")
    db.execSQL(
      """
      CREATE VIEW v_variacion_entregas AS
      SELECT
        pe.id AS pedido_id,
        pe.proveedor_id,
        pe.numero_oc,
        pe.recibido_en,
        COUNT(pi.id) AS total_items,
        SUM(CASE WHEN pi.cantidad_recibida IS NOT NULL AND pi.cantidad_recibida < pi.cantidad - 0.0001 THEN 1 ELSE 0 END) AS items_faltantes,
        SUM(CASE WHEN pi.costo_facturado IS NOT NULL AND pi.precio_unitario IS NOT NULL AND pi.costo_facturado > pi.precio_unitario + 0.009 THEN 1 ELSE 0 END) AS items_alza_costo,
        COALESCE(SUM(COALESCE(pi.precio_unitario, 0.0) * pi.cantidad), 0.0) AS total_pedido,
        COALESCE(SUM(COALESCE(pi.costo_facturado, pi.precio_unitario, 0.0) * COALESCE(pi.cantidad_recibida, pi.cantidad)), 0.0) AS total_entregado
      FROM pedidos pe
      JOIN pedido_items pi ON pi.pedido_id = pe.id
      WHERE pe.recibido_en IS NOT NULL
      GROUP BY pe.id, pe.proveedor_id, pe.numero_oc, pe.recibido_en
      """.trimIndent()
    )
  }

  private fun createV9IntegrityObjects(db: SQLiteDatabase) {
    // Índices secundarios adicionales para eliminar table-scans en imágenes, historial, cuentas y OC
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_productos_imagen ON productos(imagen_ruta) WHERE imagen_ruta IS NOT NULL")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_hist_precios_catalogo ON historial_precios(catalogo_id) WHERE catalogo_id IS NOT NULL")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_pedidos_prov_estado_pago ON pedidos(proveedor_id, estado, estado_pago)")
    // Garantizar que los triggers FTS4 solo se disparen cuando cambian columnas textuales indexadas
    db.execSQL("DROP TRIGGER IF EXISTS trg_productos_fts_au")
    db.execSQL(
      """
      CREATE TRIGGER trg_productos_fts_au BEFORE UPDATE OF nombre, codigo, unidad, categoria ON productos BEGIN
        DELETE FROM productos_fts WHERE docid = old.id;
      END
      """.trimIndent()
    )
    db.execSQL("DROP TRIGGER IF EXISTS trg_productos_fts_au_after")
    db.execSQL(
      """
      CREATE TRIGGER trg_productos_fts_au_after AFTER UPDATE OF nombre, codigo, unidad, categoria ON productos BEGIN
        INSERT INTO productos_fts(docid, nombre, codigo, unidad, categoria)
        VALUES (new.id, new.nombre, new.codigo, new.unidad, new.categoria);
      END
      """.trimIndent()
    )
    // Índice parcial para numeración de OC (no único si existiesen históricos duplicados heredados, pero indexado)
    runCatching {
      db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_pedidos_numero_oc_uidx ON pedidos(numero_oc) WHERE numero_oc != ''")
    }.onFailure {
      db.execSQL("CREATE INDEX IF NOT EXISTS idx_pedidos_numero_oc ON pedidos(numero_oc) WHERE numero_oc != ''")
    }
    createProveedoresResumenView(db)
    createCuentasPorPagarView(db)
  }

  private fun createOrderDraftTable(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS order_draft (
        id INTEGER PRIMARY KEY CHECK (id = 1),
        draft_json TEXT NOT NULL,
        updated_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
  }

  private fun createPriceHistoryTable(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS historial_precios (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        proveedor_id INTEGER NOT NULL,
        producto_id INTEGER,
        isaac_pos_id TEXT,
        catalogo_id INTEGER,
        nombre_producto TEXT NOT NULL,
        unidad TEXT NOT NULL DEFAULT 'u',
        precio_original REAL NOT NULL,
        moneda TEXT NOT NULL DEFAULT 'USD',
        tasa_usada_bs REAL,
        costo_unitario_usd REAL NOT NULL,
        registrado_en INTEGER NOT NULL,
        FOREIGN KEY (proveedor_id) REFERENCES proveedores(id) ON DELETE CASCADE,
        FOREIGN KEY (producto_id) REFERENCES productos(id) ON DELETE SET NULL,
        FOREIGN KEY (catalogo_id) REFERENCES catalogos(id) ON DELETE SET NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_hist_precios_prov ON historial_precios(proveedor_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_hist_precios_pos ON historial_precios(isaac_pos_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_hist_precios_prod ON historial_precios(producto_id)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_hist_precios_fecha ON historial_precios(registrado_en DESC)")
  }

  private fun createIsaacPosCacheTable(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS isaac_pos_cache (
        producto_id TEXT PRIMARY KEY,
        sucursal_id TEXT NOT NULL DEFAULT 'principal',
        codigo_barra TEXT NOT NULL DEFAULT '',
        nombre TEXT NOT NULL,
        categoria TEXT NOT NULL DEFAULT '',
        precio_venta REAL,
        stock_actual REAL NOT NULL DEFAULT 0,
        proveedor_nombre_remoto TEXT NOT NULL DEFAULT '',
        proveedor_telefono_remoto TEXT NOT NULL DEFAULT '',
        unidad_pedido TEXT NOT NULL DEFAULT 'u',
        costo_unitario REAL,
        stock_minimo REAL NOT NULL DEFAULT 5,
        sincronizado_en INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_isaac_cache_categoria ON isaac_pos_cache(categoria)")
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_isaac_cache_stock ON isaac_pos_cache(stock_actual)")
  }

  private fun createV10MultiDraftAndPaymentsObjects(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS order_drafts (
        proveedor_id INTEGER PRIMARY KEY,
        draft_json TEXT NOT NULL,
        updated_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS pedido_pagos (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        pedido_id INTEGER NOT NULL,
        monto REAL NOT NULL CHECK (monto > 0),
        moneda TEXT NOT NULL DEFAULT 'USD',
        tasa_bcv REAL,
        metodo TEXT NOT NULL DEFAULT 'Transferencia',
        referencia TEXT NOT NULL DEFAULT '',
        comprobante_ruta TEXT,
        registrado_en INTEGER NOT NULL,
        notas TEXT NOT NULL DEFAULT '',
        FOREIGN KEY (pedido_id) REFERENCES pedidos(id) ON DELETE CASCADE
      )
      """.trimIndent()
    )
    db.execSQL("CREATE INDEX IF NOT EXISTS idx_pedido_pagos_pedido ON pedido_pagos(pedido_id, registrado_en DESC)")
  }

  private fun migrateLegacyDraftAndPaymentsToV10(db: SQLiteDatabase) {
    // 1. Migrar borrador único heredado (order_draft id=1) a order_drafts
    runCatching {
      db.rawQuery("SELECT draft_json, updated_at FROM order_draft WHERE id = 1", null).use { c ->
        if (c.moveToFirst()) {
          val raw = c.getString(0)
          val updatedAt = c.getLong(1)
          val matchProvId = Regex(""""proveedorId"\s*:\s*(\d+)""").find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
          db.execSQL(
            "INSERT OR IGNORE INTO order_drafts (proveedor_id, draft_json, updated_at) VALUES (?, ?, ?)",
            arrayOf(matchProvId, raw, updatedAt),
          )
        }
      }
    }
    // 2. Migrar pagos agregados previos en pedidos (monto_pagado > 0) a filas de pedido_pagos
    runCatching {
      db.execSQL(
        """
        INSERT INTO pedido_pagos (pedido_id, monto, moneda, tasa_bcv, metodo, referencia, registrado_en, notas)
        SELECT id, monto_pagado, COALESCE(NULLIF(moneda, ''), 'USD'), tasa_aplicada_bs,
               'Pago registrado', '', COALESCE(enviado_en, creado_en), 'Migrado automáticamente desde v9'
        FROM pedidos
        WHERE monto_pagado > 0
          AND NOT EXISTS (SELECT 1 FROM pedido_pagos pp WHERE pp.pedido_id = pedidos.id)
        """.trimIndent()
      )
    }
  }

  companion object {
    const val DATABASE_NAME = "pedidos_proveedores.db"
    const val DATABASE_VERSION = 10
  }
}
