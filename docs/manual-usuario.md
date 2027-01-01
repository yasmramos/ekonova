# Manual de usuario

Este manual describe el uso diario de Ekonova desde la interfaz de escritorio
JavaFX. La interfaz web opcional (`--web`) mantiene las mismas operaciones.

## 1. Inicio de sesion

1. Ejecute `java -jar target/ekonova.jar` (o el acceso directo de su instalacion).
2. En la ventana **Ekonova - Acceso**, escriba su usuario y clave.
3. La primera vez, el sistema muestra `admin / admin123`. Use el boton **Clave**
   de la barra superior para cambiarla.

La barra superior muestra la empresa, el periodo vigente, su estado
(`ABIERTO`/`CERRADO`) y el usuario conectado. **Clave** permite cambiar la
contrasena y **Salir** cierra la sesion.

## 2. Navegacion

El menu lateral agrupa:

- **Operacion**: Inicio, Comprobantes, Mayor, Balance, Apertura de saldos, Cierres.
- **Modulos**: Caja y banco, Inventarios, Facturacion, Cobros y pagos, Activos
  fijos, Nominas.
- **Control**: Reportes, Auditoria y salvas, Ayuda.

Cada pantalla consulta los servicios locales. Si cierra sesion, vuelva a entrar;
no se pierde lo ya guardado.

## 3. Contabilidad

### 3.1 Comprobantes

1. Entre en **Comprobantes**.
2. Pulse **Nuevo comprobante**.
3. Complete fecha, tipo, documento y descripcion.
4. Agregue al menos dos partidas: cuenta, descripcion, debe y haber.
5. Guarde. El comprobante queda en estado `CUADRADO` o `DESCUADRADO`.
6. Use **Postear** para traspasarlo al Mayor. Un comprobante descuadrado no se
   puede postear.
7. Un comprobante posteado no se elimina; use la anulacion con contrapartida.

Los filtros por mes y estado permiten localizar comprobantes. **Ver** muestra el
detalle y **Reimprimir rango** genera el listado.

### 3.2 Mayor

Seleccione la cuenta y el rango de meses. El mayor muestra saldo inicial,
movimientos del periodo, totales y saldo final. Solo aparecen comprobantes
posteados.

### 3.3 Balance de comprobacion

Muestra saldo inicial, debe, haber y saldo final por cuenta afectable. El aviso
inferior indica si el balance esta cuadrado. **Ver reporte** genera el texto
imprimible y **Guardar** lo archiva como salva.

### 3.4 Apertura de saldos

Permite registrar los saldos iniciales del ejercicio. Use una cuenta afectable y
un importe; el sistema crea el comprobante de apertura correspondiente. La
apertura solo se realiza al inicio del periodo.

### 3.5 Cierres

Antes de cerrar el mes:

1. Cierre cada modulo operativo con **Cerrar modulo**.
2. Compruebe que no haya comprobantes sin postear.
3. Cree una salva si desea conservar una copia manual.

Despues:

- **Cerrar mes** exige confirmacion y crea una salva automatica.
- **Emitir Balance General** y **Emitir Estado de Resultados** generan los
  estados del periodo.
- **Cerrar cuentas nominales** traslada ingresos y gastos al resultado.
- **Cerrar ejercicio** solo se habilita cuando el mes 12 esta cerrado, los
  estados emitidos y las cuentas nominales cerradas. Abre enero del ano
  siguiente.

## 4. Caja y banco

### 4.1 Cuentas bancarias

**Nueva cuenta** pide banco, numero, moneda, cuenta contable (por ejemplo `102`)
y saldo inicial.

### 4.2 Movimientos

**Capturar movimiento** registra ingresos o egresos con contrapartida contable.
Cada movimiento genera su comprobante y queda pendiente de conciliar.

### 4.3 Conciliacion

Seleccione la cuenta, la fecha y el saldo del estado de cuenta. Marque los
movimientos conciliados y ejecute **Conciliar**. El resultado es `CUADRADA` o
`DESCUADRADA`; la diferencia queda registrada.

### 4.4 Flujo de caja

El reporte de flujo agrupa ingresos y egresos del periodo por cuenta bancaria.

## 5. Inventarios

1. Cree el almacen con **Nuevo almacen**.
2. Cree el producto con **Nuevo producto**: codigo, nombre, unidad, almacen,
   cuenta contable y existencia/precio inicial.
3. **Capturar movimiento** permite entrada o salida por lote. Indique producto,
   cantidad, costo o precio y la cuenta de contrapartida.
4. Postee el lote. Las existencias y el importe se actualizan por costo promedio.
5. **Submayor** muestra el historial del producto.

Reportes: productos, saldos, ociosos, lento movimiento y conteo 100%.

## 6. Facturacion

1. **Emitir factura**: cliente, fecha, vencimiento, descuento global y lineas
   (producto, descripcion, cantidad, precio).
2. Al emitir, el sistema descuenta existencias, registra el costo de ventas y crea
   la cuenta por cobrar.
3. **Ver** muestra el detalle; **Cancelar** anula la factura si aun no tiene
   cobros.
4. **Pedidos**: registre pedidos pendientes y facturelos cuando se entreguen.

Reportes: vencimientos, pedidos pendientes y facturas del periodo.

## 7. Cobros y pagos

- **Nuevo documento** registra una cuenta por cobrar (`CXC`) o por pagar (`CXP`)
  con tercero, documento, fecha, vencimiento e importe.
- **Cobrar/Pagar** aplica el importe a los documentos pendientes. Si no se indica
  documento, se aplica FIFO por vencimiento.
- La cuenta de caja o banco se selecciona entre las cuentas afectables.
- **Edades** muestra la antiguedad de saldos por rangos.

## 8. Activos fijos

1. **Cargar activo**: codigo, nombre, area, cuenta contable, valor, valor
   residual, vida util en meses y fecha de alta.
2. **Depreciar** calcula la depreciacion lineal del mes y genera el comprobante.
3. El consecutivo y la ficha muestran depreciacion acumulada y valor neto.

## 9. Nominas

1. **Nuevo trabajador**: codigo, nombre, salario basico y categoria.
2. **Retenciones**: descuentos adicionales por trabajador.
3. **Calcular nomina**: seleccione tipo, fecha y trabajadores con dias
   trabajados. El sistema calcula bruto, seguridad social, impuesto, otros
   descuentos, neto y acumulacion de vacaciones.
4. El calculo deja el neto en **Nominas por pagar**; el pago se registra como
   cuenta por pagar o movimiento de caja/banco.
5. **Submayor de vacaciones** muestra dias e importe acumulados.

## 10. Reportes

Seleccione el reporte, la cuenta o tercero cuando aplique, y el rango de fechas.
**Ver reporte** muestra la vista previa; **Guardar en archivo** archiva el texto
en la carpeta de datos; **Imprimir** copia el contenido para imprimirlo desde el
sistema.

## 11. Auditoria y salvas

- **Auditoria** lista fecha, usuario, proceso y detalle de las operaciones.
- **Salvas** permite crear un respaldo, listar los existentes y restaurar uno.
- Restaurar reemplaza la base actual. Cree una salva previa antes de restaurar.

## 12. Ayuda

**Ayuda** muestra el procedimiento recomendado para cada proceso y las reglas de
negocio asociadas.

## 13. Mensajes frecuentes

| Mensaje | Causa y solucion |
| --- | --- |
| `La cuenta X es de agrupacion` | Seleccione una subcuenta afectable. |
| `El comprobante no esta cuadrado` | Revise debe y haber antes de postear. |
| `El periodo esta cerrado` | Use el periodo vigente o reabra segun el procedimiento. |
| `Sesion expirada` | Vuelva a iniciar sesion. |
| `No hay periodo abierto` | Ejecute el cierre anual o abra el periodo correspondiente. |
| `La existencia del producto X es insuficiente` | Registre una entrada o ajuste la cantidad facturada. |
