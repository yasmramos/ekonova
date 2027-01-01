# Ekonova

Sistema contable-financiero para Cuba, escrito en Java 25 y modelado sobre la
**Resolucion No. 340/2004** del Ministerio de Finanzas y Precios (Gaceta Oficial
de la Republica de Cuba). Incluye contabilidad por partida doble, caja y banco,
inventarios, cobros y pagos, facturacion, activos fijos, nominas, reportes,
auditoria y respaldos, con interfaz de escritorio JavaFX, interfaz web opcional y
linea de comandos.

## Alcance

- Plan de cuentas cubano con cuentas afectables y de agrupacion.
- Comprobantes con partidas, posteo, anulacion y control de cuadre.
- Multimoneda CUP / USD / MLC con tasa de cambio a CUP.
- Control de periodos: apertura, cierre por modulo, cierre mensual y anual.
- Submayores de clientes, proveedores, inventario, activos y vacaciones.
- Salvas SQL y restauracion desde la interfaz o la CLI.
- Auditoria de todas las operaciones sensibles.
- Interfaz de escritorio JavaFX 27 con arquitectura MVVM: login, panel, navegacion
  lateral, dialogos y ViewModel con estado observable.
- Interfaz web opcional sin dependencias externas (HTML/CSS/JS servidos por el propio jar).
- Persistencia H2 con Ebean ORM para las entidades migradas y JDBC para el resto
  del esquema, compartiendo el mismo pool de conexiones.

## Requisitos

- Java 25 (JDK).
- Maven 3.9 o superior.
- Sistema operativo Linux, Windows o macOS. No requiere base de datos externa:
  H2 se ejecuta embebido en modo archivo. Las dependencias JavaFX se resuelven
  para la plataforma de compilacion (Linux por defecto, perfiles `javafx-windows`
  y `javafx-mac`).

## Compilacion

```bash
mvn -q -DskipTests package
```

El artefacto queda en `target/ekonova.jar`. Para ejecutar las pruebas:

```bash
mvn test
```

## Ejecucion

```bash
java -jar target/ekonova.jar
```

Por defecto crea los datos en `~/ekonova`, usa la empresa `demo` y abre la
interfaz de escritorio JavaFX. En Linux requiere un entorno grafico o Xvfb para
ejecucion sin pantalla.

Para usar la interfaz web en lugar del escritorio:

```bash
java -jar target/ekonova.jar --web --puerto=12000
```

En un servidor sin pantalla use `--web`; la interfaz JavaFX necesita un entorno
grafico (o `xvfb-run` para pruebas).

Opciones:

```bash
java -jar target/ekonova.jar \
  --datos=/var/lib/ekonova \
  --empresa=miempresa \
  --puerto=12000 \
  --demo
```

| Opcion | Descripcion |
| --- | --- |
| `--datos=RUTA` | Carpeta donde se guardan la base de datos y los respaldos. |
| `--empresa=NOMBRE` | Nombre logico de la instalacion; define el archivo H2. |
| `--web` | Inicia la interfaz web en lugar de la ventana JavaFX. |
| `--puerto=N` | Puerto HTTP de la interfaz web. |
| `--demo` | Carga datos de demostracion si la base esta vacia. |
| `--cli` | Abre la linea de comandos interactiva. |
| `--reporte=TIPO[:PARAM]` | Imprime un reporte y termina (util para cron). |
| `--salir` | Con `--reporte`, termina sin abrir la interfaz. |

Variables de entorno equivalentes: `EKONOVA_DATOS` y `EKONOVA_PUERTO`.

## Primer acceso

La primera ejecucion crea el usuario `admin` con la clave `admin123`. Cambie la
clave desde el boton **Clave** de la barra superior antes de usar datos reales.

## Datos de demostracion

Con `--demo` se cargan, solo si la base esta vacia:

- Empresa demo y periodo contable vigente.
- Apertura de saldos por 360,000.00 CUP.
- Facturas, cobros, cuenta por pagar, nomina, depreciacion y conciliacion bancaria.
- Productos, almacenes, activo fijo y trabajadores de ejemplo.

## Modulos de la interfaz de escritorio

| Modulo | Contenido |
| --- | --- |
| Inicio | Resumen del periodo, indicadores y accesos rapidos. |
| Comprobantes | Alta, consulta, posteo, anulacion y reimpresion de comprobantes. |
| Mayor | Consulta de mayor por cuenta y periodo. |
| Balance | Balance de comprobacion con verificacion de cuadre. |
| Apertura de saldos | Carga inicial de saldos por cuenta. |
| Cierres | Cierre por modulo, cierre mensual, estados financieros y cierre anual. |
| Caja y banco | Cuentas bancarias, movimientos, conciliacion y flujo de caja. |
| Inventarios | Almacenes, productos, apertura, entradas, salidas y reportes. |
| Facturacion | Facturas, pedidos, vencimientos y relacion de facturas. |
| Cobros y pagos | Documentos por cobrar/pagar, aplicaciones y analisis de edades. |
| Activos fijos | Fichas, depreciacion lineal y consecutivo de activos. |
| Nominas | Trabajadores, calculo de nomina, retenciones y vacaciones. |
| Reportes | Balance general, estado de resultados y reportes reglamentarios. |
| Auditoria y salvas | Traza de auditoria y respaldos/restauracion. |
| Ayuda | Ayuda contextual por proceso. |

## Linea de comandos

```bash
java -jar target/ekonova.jar --cli
```

El menu interactivo permite operar contabilidad, caja, inventario, facturacion,
cobros, activos, nominas, reportes, salvas y auditoria sin navegador.

Reportes no interactivos:

```bash
java -jar target/ekonova.jar --reporte=balance --salir
java -jar target/ekonova.jar --reporte=resultados --salir
java -jar target/ekonova.jar --reporte=comprobacion --salir
java -jar target/ekonova.jar --reporte=mayor:101 --salir
java -jar target/ekonova.jar --reporte=inventario --salir
java -jar target/ekonova.jar --reporte=edades --salir
java -jar target/ekonova.jar --reporte=activos --salir
java -jar target/ekonova.jar --reporte=auditoria --salir
```

## Reglas contables principales

- Todo comprobante debe tener al menos dos partidas y solo admite cuentas
  afectables (no de agrupacion).
- El posteo exige que el comprobante este cuadrado; un comprobante descuadrado
  puede guardarse como borrador, pero no postearse.
- Un comprobante posteado no se elimina: se anula con contrapartida.
- No se permiten movimientos en periodos cerrados.
- Las cuentas nominales (ingresos y gastos) se cierran contra el resultado del
  ejercicio.
- Los saldos en USD/MLC se convierten a CUP con la tasa registrada en la tabla
  `moneda`; los reportes se expresan en CUP.

## Multimoneda

Monedas iniciales:

| Codigo | Nombre | Tasa a CUP |
| --- | --- | --- |
| CUP | Peso cubano | 1.00 |
| USD | Dolar estadounidense | 24.00 |
| MLC | Moneda libremente convertible | 24.00 |

Las tasas son parametrizables. Cada partida guarda importe en moneda original e
importe en CUP (`debe_cup`, `haber_cup`), de modo que el mayor y los estados
financieros siempre cuadran en moneda nacional.

## Periodos y cierres

1. Cierre cada modulo operativo del mes (caja, inventario, cobros, facturacion,
   activos, nominas).
2. Verifique que no existan comprobantes sin postear.
3. Ejecute el cierre mensual; el sistema exige confirmacion y crea una salva.
4. Para el cierre anual: emita Balance General y Estado de Resultados, cierre las
   cuentas nominales y ejecute el cierre del ejercicio. Se abre enero del ano
   siguiente.

## Respaldos

- Los respaldos se guardan como scripts SQL en la carpeta de datos.
- Cada cierre mensual/anual crea una salva automatica.
- Desde **Auditoria y salvas** puede crear, listar y restaurar respaldos.
- Restaurar un respaldo reemplaza la base actual; haga una salva previa.

## Pruebas

La suite JUnit 5 cubre:

- Creacion, posteo y cuadre de comprobantes; rechazo de cuentas de agrupacion y
  periodos cerrados; conversion multimoneda.
- Inventario por costo promedio, facturacion con descarga de existencias y
  cobros FIFO.
- Depreciacion lineal, nomina con retenciones y acumulacion de vacaciones.
- Conciliacion bancaria.
- Cierre mensual y cierre anual completo.
- Usuarios con Ebean ORM: creacion, autenticacion y cambio de clave.
- Utilidades de la interfaz JavaFX (formato de fechas e importes).

## Estructura del proyecto

```text
src/main/java/cu/ekonova/
  activos/        Activos fijos y depreciacion
  auditoria/      Traza de auditoria
  caja/           Caja, banco y conciliacion
  cli/            Menu interactivo
  cobros/         Cuentas por cobrar/pagar
  config/         Configuracion de la instalacion
  contabilidad/   Plan de cuentas, comprobantes, mayor, periodos
  core/           Dinero, usuario, parametros, errores de negocio
  db/             Acceso H2, contexto Ebean y esquema
  db/entity/      Entidades ORM de Ebean
  facturacion/    Facturas y pedidos
  inventario/     Almacenes, productos y movimientos
  nomina/         Trabajadores, nominas y vacaciones
  reportes/       Estados financieros y reportes
  respaldos/      Salvas y restauracion
  fx/             Interfaz de escritorio JavaFX
  fx/viewmodel/   Estado y comandos MVVM de las pantallas
  web/            Servidor HTTP y API REST
src/main/resources/
  schema.sql      Esquema de la base
  seed.sql        Plan de cuentas, monedas, parametros y terceros iniciales
  fx.css          Tema visual de la interfaz JavaFX
  web/            Interfaz web opcional (HTML, CSS, JS)
docs/             Manuales de usuario, explotacion y arquitectura
```

## Aviso

Ekonova es una implementacion de referencia. Antes de usarlo para llevar
contabilidad oficial, valide el plan de cuentas, las tasas, los parametros de
nomina y los formatos de reporte contra las normas vigentes y la practica de su
entidad. La Resolucion 340/2004 incluida en el repositorio es la fuente normativa
de referencia.
