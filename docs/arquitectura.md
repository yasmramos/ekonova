# Arquitectura de Ekonova

## 1. Vista general

Ekonova es una aplicacion Java 25 de una sola unidad desplegable (jar). La capa
de presentacion principal es JavaFX; la interfaz web y la CLI son alternativas
opcionales. La logica de negocio vive en servicios por modulo y la persistencia
usa H2 embebido en modo archivo, con JDBC para el esquema existente y Ebean ORM
para las entidades migradas.

```text
JavaFX (escritorio)  /  Navegador (web opcional)  /  CLI
      |                        |                       |
      v                        v                       v
EkonovaFxApp            WebServer (com.sun.net.httpserver)  o  Cli
      |                        |                       |
      +------------------------+-----------------------+
                               |
                               v
Aplicacion (composicion y contexto)
      |
      +--> contabilidad: cuentas, comprobantes, mayor, periodos, cierres
      +--> caja: cuentas bancarias, movimientos, conciliacion, flujo
      +--> inventario: almacenes, productos, lotes, existencias
      +--> facturacion: facturas, pedidos
      +--> cobros: documentos CxC/CxP, aplicaciones, edades
      +--> activos: fichas, depreciacion
      +--> nomina: trabajadores, calculos, vacaciones
      +--> reportes: estados financieros y listados
      +--> auditoria: traza y respaldos
      |
      v
Db (JDBC/H2) ---> schema.sql, seed.sql
      ^
      |
EbeanOrm (Ebean 19, mismo pool H2) ---> UsuarioService
```

## 2. Capas

| Capa | Paquete | Responsabilidad |
| --- | --- | --- |
| Entrada | `fx`, `web`, `cli` | Interfaz JavaFX, transporte HTTP/JSON y menu interactivo. No contiene reglas contables. |
| Composicion | `Aplicacion`, `Main`, `Demo`, `config` | Construye servicios, abre la base y carga datos iniciales. |
| Negocio | `contabilidad`, `caja`, `inventario`, `facturacion`, `cobros`, `activos`, `nomina`, `reportes`, `auditoria` | Reglas, validaciones, calculos y transacciones. |
| Dominio | `core` | `Dinero`, `Usuario`, `Parametros`, errores de negocio, utilidades. |
| Persistencia | `db` | Acceso JDBC, contexto Ebean, mapeo de filas, esquema y semilla. |

La direccion de dependencias es hacia el dominio y la persistencia. `fx`, `web`
y `cli` dependen de `Aplicacion`; los servicios no dependen de la interfaz.

## 3. Modulos y dependencias

- `ComprobanteService` valida partidas, convierte moneda y postea contra
  `comprobante`/`partida`.
- `MayorService` calcula mayores y balances a partir de partidas posteadas.
- `PeriodoService` controla apertura/cierre y expone `exigirAbierto`.
- `CierreService` coordina cierres de modulo, mensual y anual; usa
  `ComprobanteService`, `PeriodoService` y `RespaldoService`.
- `CajaService` registra movimientos bancarios y conciliaciones; genera
  comprobantes con contrapartida.
- `CobrosService` registra CxC/CxP, aplica cobros/pagos FIFO y refleja el
  movimiento en el submayor bancario cuando la cuenta de caja es bancaria.
- `FacturacionService` emite facturas, descuenta inventario y crea la CxC.
- `InventarioService` mantiene existencias por costo promedio y lotes.
- `ActivosService` deprecia linealmente y genera comprobantes.
- `NominaService` calcula bruto, retenciones, neto y vacaciones.
- `ReporteService` compone reportes de solo lectura.
- `RespaldoService` crea y restaura salvas en formato SQL.

## 4. Modelo de datos

Tablas principales:

| Grupo | Tablas |
| --- | --- |
| Nucleo | `empresa`, `moneda`, `parametro`, `usuario`, `periodo` |
| Contabilidad | `cuenta`, `comprobante`, `partida`, `salva`, `estado_emitido`, `cierre_modulo`, `apertura` |
| Caja | `cuenta_banco`, `movimiento_banco`, `conciliacion` |
| Inventario | `almacen`, `producto`, `lote_inventario`, `movimiento_inventario` |
| Comercial | `tercero`, `factura`, `factura_linea`, `pedido`, `pedido_linea`, `documento`, `cobro_pago`, `aplicacion` |
| Activos | `activo_fijo`, `depreciacion`, `movimiento_activo` |
| Nomina | `trabajador`, `nomina`, `nomina_detalle`, `retencion` |
| Control | `auditoria`, `modulo_instalado`, `ayuda` |

Cada partida guarda `debe`, `haber`, `debe_cup` y `haber_cup`. Los reportes y
balances usan las columnas en CUP; el detalle conserva la moneda original.

### 4.1 Persistencia con Ebean

- `EbeanOrm` construye un `Database` de Ebean 19 sobre el mismo
  `JdbcConnectionPool` de `Db`, sin abrir un segundo pool ni generar DDL.
- Las entidades viven en `db/entity` y se mejoran en tiempo de compilacion con
  `ebean-maven-plugin`; el jar incluye las clases ya mejoradas.
- `UsuarioService` usa Ebean para autenticar, listar, crear usuarios y cambiar
  claves. El resto de los servicios conserva JDBC mientras se migran por modulo.
- `Aplicacion` expone `orm` y cierra Ebean antes de liberar el pool H2.

## 5. Invariantes contables

1. Un comprobante tiene al menos dos partidas y una sola cuenta por partida.
2. Solo se permiten cuentas activas y afectables.
3. `debe` y `haber` no pueden ser negativos ni simultaneos en una partida.
4. El posteo exige `sum(debe_cup) == sum(haber_cup)`.
5. Un comprobante posteado no se elimina; se anula con contrapartida.
6. No se registran movimientos en periodos cerrados.
7. La apertura se realiza una vez por ejercicio y no se mezcla con operaciones.
8. El cierre mensual exige modulos cerrados, comprobantes posteados y salva.
9. El cierre anual exige estados emitidos y cuentas nominales cerradas.
10. Toda operacion sensible deja traza en `auditoria`.

## 6. Multimoneda

`moneda` guarda la tasa a CUP. `ComprobanteService` multiplica el importe por la
tasa y redondea a dos decimales para `debe_cup`/`haber_cup`. El resultado es que
el mayor y los estados financieros siempre estan en CUP, mientras el detalle
conserva USD/MLC.

## 7. Periodos y cierres

`periodo` tiene estado `ABIERTO`/`CERRADO`. `PeriodoService.vigente()` devuelve
el primer periodo abierto; si no existe, el ultimo disponible. `CierreService`:

- `cerrarModulo`: marca el modulo del periodo como cerrado.
- `cerrarMensual`: valida modulos, comprobantes y salva; cierra el periodo y
  abre el siguiente mes.
- `cerrarCuentasNominales`: genera el comprobante de cierre de ingresos/gastos
  contra `320 Resultado del ejercicio`.
- `cerrarAnual`: exige mes 12 cerrado, estados emitidos y nominales cerradas;
  abre enero del siguiente ejercicio.

## 8. API web

Prefijo `/api`. Autenticacion por token Bearer emitido en `/api/login`.

| Metodo | Ruta | Uso |
| --- | --- | --- |
| POST | `/api/login` | Iniciar sesion. |
| POST | `/api/clave` | Cambiar la clave del usuario autenticado. |
| GET | `/api/estado` | Empresa, periodo y usuario. |
| GET/POST | `/api/comprobantes` | Listar/crear comprobantes. |
| POST | `/api/comprobantes/{id}/postear` | Postear. |
| POST | `/api/comprobantes/{id}/anular` | Anular. |
| GET | `/api/mayor` | Mayor por cuenta. |
| GET | `/api/balance` | Balance de comprobacion. |
| GET/POST | `/api/caja/...` | Cuentas, movimientos, conciliacion. |
| GET/POST | `/api/inventario/...` | Almacenes, productos, lotes. |
| GET/POST | `/api/facturas`, `/api/pedidos` | Facturacion. |
| GET/POST | `/api/cobros/...` | Documentos y aplicaciones. |
| GET/POST | `/api/activos/...` | Activos y depreciacion. |
| GET/POST | `/api/nominas/...` | Nominas y trabajadores. |
| GET | `/api/reportes/...` | Reportes y vistas previas. |
| GET/POST | `/api/salvas...` | Respaldos. |
| GET | `/api/auditoria` | Traza. |
| GET/POST | `/api/datos/exportar`, `/api/datos/importar` | Exportacion/importacion. |

Las respuestas son JSON; los errores de negocio se devuelven con codigo 400 y
mensaje en espanol.

## 9. Interfaces

### 9.1 Escritorio JavaFX (MVVM)

- `EkonovaFxApp` crea la `Aplicacion`, muestra el login y abre el shell.
- `FxShell` compone la barra superior, la navegacion lateral y el area de trabajo;
  implementa `Navegador` para que los ViewModel soliciten navegacion o recarga.
- Las vistas `FxLogin`, `FxDashboard`, `FxContabilidad`, `FxModulos` y
  `FxReportes` solo construyen controles, enlazan propiedades y delegan las
  acciones en un ViewModel. `FxPartidas` sigue siendo el editor reutilizable de
  lineas de comprobante.
- El paquete `fx.viewmodel` contiene el estado observable y los comandos de cada
  pantalla (`LoginViewModel`, `ComprobantesViewModel`, `CajaViewModel`, etc.).
  `ViewModel` concentra ocupado/error/aviso; `Comando` expone `ejecutable` y
  `ejecutando`; `Confirmador`, `Visor` y `Navegador` desacoplan los dialogos, la
  salida de reportes y la navegacion.
- `FxUtil` centraliza botones, tablas, dialogos, formatos y mensajes en espanol;
  `FxUtil.mensajes(viewModel)` presenta los avisos y errores publicados.
- `fx.css` define el tema visual.
- Los ViewModel invocan los servicios de `Aplicacion`; las vistas no contienen
  reglas contables ni acceso directo a la persistencia.

### 9.2 Web opcional

- Se inicia con `--web` y usa `WebServer` (`com.sun.net.httpserver`).
- `index.html` define el contenedor y la pantalla de login.
- `style.css` contiene el diseno responsive (barra lateral, tarjetas, tablas,
  modales, impresion).
- `app.js` mantiene el estado de sesion y periodo, renderiza vistas y llama a la
  API. No usa frameworks ni dependencias externas.

## 10. Pruebas

`src/test/java` usa JUnit 5 y bases H2 temporales por prueba:

- `ContabilidadTest`: comprobantes, cuentas de agrupacion, periodos cerrados,
  multimoneda y balance.
- `ModulosTest`: inventario, facturacion, cobros, activos, nomina y conciliacion.
- `CierresTest`: cierre mensual y anual.
- `UsuarioServiceTest`: creacion, autenticacion y cambio de clave con Ebean sobre
  H2 real.
- `FxUtilTest`: formatos de fecha e importes usados por la interfaz JavaFX.
- `ViewModelTest`: estado de los ViewModel, captura de errores y comandos
  ejecutables.
- `ComprobantesViewModelTest`: integracion real de captura, creacion y posteo
  de un comprobante.
- `ReportesViewModelTest`: generacion de la solicitud de reporte y del mayor.

Ejecucion:

```bash
mvn test
```
