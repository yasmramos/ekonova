/* Ekonova - interfaz web */
const $ = (s) => document.querySelector(s);
const state = {
  token: localStorage.getItem('ekonova_token') || null,
  usuario: null,
  empresa: '',
  periodo: null,
  monedas: [],
  cuentas: [],
  vista: 'inicio',
  comprobantes: [],
  filtro: { ejercicio: null, mes: null, estado: '' },
  ultimoReporte: null
};

const MESES = ['Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio', 'Julio', 'Agosto',
  'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'];

function esc(v) {
  return String(v === null || v === undefined ? '' : v)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
}
function fmt(v) {
  if (v === null || v === undefined || v === '') return '';
  const n = Number(v);
  if (Number.isNaN(n)) return esc(v);
  return n.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}
function hoy() {
  const d = new Date();
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}
function toast(msg, tipo) {
  const t = $('#toast');
  t.textContent = msg;
  t.className = 'toast ' + (tipo || '');
  setTimeout(() => t.classList.add('hidden'), 4200);
}

async function api(method, ruta, cuerpo) {
  const opciones = { method, headers: {} };
  if (state.token) opciones.headers['Authorization'] = 'Bearer ' + state.token;
  if (cuerpo !== undefined && cuerpo !== null) {
    opciones.headers['Content-Type'] = 'application/json';
    opciones.body = JSON.stringify(cuerpo);
  }
  const respuesta = await fetch('/api' + ruta, opciones);
  let datos = null;
  try { datos = await respuesta.json(); } catch (e) { datos = { error: respuesta.statusText }; }
  if (!respuesta.ok) {
    const error = new Error(datos.error || ('Error ' + respuesta.status));
    error.status = respuesta.status;
    throw error;
  }
  return datos;
}

function abrirModal(titulo, html) {
  $('#modal-titulo').textContent = titulo;
  $('#modal-cuerpo').innerHTML = html;
  $('#modal').classList.remove('hidden');
}
function cerrarModal() { $('#modal').classList.add('hidden'); }

function opcionesCuentas(seleccion) {
  return state.cuentas.map(c => `<option value="${esc(c.codigo)}" ${c.codigo === seleccion ? 'selected' : ''}>${esc(c.codigo)} - ${esc(c.nombre)}</option>`).join('');
}
function opcionesMonedas(seleccion) {
  return state.monedas.map(m => `<option value="${esc(m.codigo)}" ${m.codigo === seleccion ? 'selected' : ''}>${esc(m.codigo)} (tasa ${fmt(m.tasaCup)})</option>`).join('');
}
function nombreCuenta(codigo) {
  const c = state.cuentas.find(x => x.codigo === codigo);
  return c ? c.nombre : codigo;
}

/* ---------- Sesion y navegacion ---------- */
async function iniciar() {
  try {
    const estado = await api('GET', '/estado');
    state.usuario = estado.usuario;
    state.empresa = estado.empresa;
    state.periodo = estado.periodo;
    state.monedas = estado.monedas || [];
    state.cuentas = await api('GET', '/cuentas?afectables=true');
    try {
      state.productos = await api('GET', '/inventario/productos');
      state.almacenes = await api('GET', '/inventario/almacenes');
    } catch (e) { state.productos = []; state.almacenes = []; }
    $('#login').classList.add('hidden');
    $('#app').classList.remove('hidden');
    $('#empresa-info').innerHTML = '<strong>' + esc(state.empresa) + '</strong>';
    actualizarBarra();
    navegar('inicio');
  } catch (e) {
    localStorage.removeItem('ekonova_token');
    state.token = null;
    $('#login').classList.remove('hidden');
    $('#app').classList.add('hidden');
    if (e.status === 401) toast('Sesion expirada. Inicie sesion nuevamente.', 'error');
    else toast(e.message, 'error');
  }
}

function actualizarBarra() {
  if (!state.periodo) return;
  const p = state.periodo;
  $('#periodo-info').innerHTML = 'Periodo: <strong>' + MESES[p.mes - 1] + ' ' + p.ejercicio + '</strong> ' +
    '<span class="chip ' + (p.estado === 'ABIERTO' ? '' : 'cerrado') + '">' + p.estado + '</span>';
  $('#usuario-info').innerHTML = 'Usuario: <strong>' + esc(state.usuario.nombre) + '</strong> (' + esc(state.usuario.rol) + ')';
}

function navegar(vista) {
  state.vista = vista;
  document.querySelectorAll('.nav-btn').forEach(b => b.classList.toggle('activo', b.dataset.vista === vista));
  const titulos = {
    inicio: 'Inicio', comprobantes: 'Comprobantes de operaciones', mayor: 'Consulta al Mayor',
    balance: 'Balance de comprobacion', apertura: 'Apertura de saldos', cierres: 'Cierres contables',
    caja: 'Efectivo, caja y banco', inventario: 'Inventarios', facturacion: 'Facturacion',
    cobros: 'Cobros y pagos', activos: 'Activos fijos tangibles', nominas: 'Nominas',
    reportes: 'Reportes', auditoria: 'Auditoria, salvas y datos', ayuda: 'Ayuda en linea'
  };
  $('#titulo-vista').textContent = titulos[vista] || vista;
  const contenedor = $('#contenido');
  contenedor.innerHTML = '<div class="vacio">Cargando...</div>';
  Promise.resolve((vistas[vista] || vistas.inicio)()).catch(e => {
    contenedor.innerHTML = '<div class="aviso error">' + esc(e.message) + '</div>';
  });
}

document.querySelectorAll('.nav-btn').forEach(b => b.addEventListener('click', () => navegar(b.dataset.vista)));
$('#btn-clave').addEventListener('click', () => {
  abrirModal('Cambiar clave', `<div class="campos">
    <div class="campo"><label>Clave actual</label><input id="clave-actual" type="password"></div>
    <div class="campo"><label>Clave nueva</label><input id="clave-nueva" type="password"></div>
    <div class="campo"><label>Repetir clave nueva</label><input id="clave-repetir" type="password"></div></div>
    <div class="acciones" style="justify-content:flex-end;margin-top:12px"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarClave()">Actualizar clave</button></div>`);
});
window.guardarClave = async () => {
  const actual = $('#clave-actual').value;
  const nueva = $('#clave-nueva').value;
  if (nueva !== $('#clave-repetir').value) { toast('Las claves nuevas no coinciden', 'error'); return; }
  try {
    await api('POST', '/clave', { claveActual: actual, claveNueva: nueva });
    cerrarModal(); toast('Clave actualizada', 'ok');
  } catch (e) { toast(e.message, 'error'); }
};
$('#btn-salir').addEventListener('click', async () => {
  try { await api('POST', '/logout'); } catch (e) { /* ignorar */ }
  localStorage.removeItem('ekonova_token');
  state.token = null;
  location.reload();
});
$('#modal-cerrar').addEventListener('click', cerrarModal);
$('#modal').addEventListener('click', (e) => { if (e.target.id === 'modal') cerrarModal(); });
$('#form-login').addEventListener('submit', async (e) => {
  e.preventDefault();
  try {
    const r = await api('POST', '/login', {
      usuario: $('#login-usuario').value.trim(),
      clave: $('#login-clave').value
    });
    state.token = r.token;
    localStorage.setItem('ekonova_token', r.token);
    await iniciar();
  } catch (err) {
    toast(err.message, 'error');
  }
});

/* ---------- Inicio ---------- */
const vistas = {};

vistas.inicio = async () => {
  const [estado, auditoria] = await Promise.all([api('GET', '/estado'), api('GET', '/auditoria?limite=12')]);
  state.periodo = estado.periodo;
  actualizarBarra();
  const cierre = estado.cierre;
  const modulos = (estado.modulosPendientes || []).length
    ? estado.modulosPendientes.map(m => '<span class="chip cerrado">' + m + '</span>').join(' ')
    : '<span class="chip">Todos cerrados</span>';
  const filas = auditoria.map(a => `<tr><td>${esc(a.fecha.replace('T', ' ').slice(0, 19))}</td><td>${esc(a.usuario)}</td>
    <td>${esc(a.proceso)}</td><td>${esc(a.detalle)}</td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="tarjetas">
      <div class="tarjeta"><h3>Periodo vigente</h3><div class="valor">${MESES[estado.periodo.mes - 1]} ${estado.periodo.ejercicio}</div>
        <div class="nota">Estado: ${esc(estado.periodo.estado)}</div></div>
      <div class="tarjeta"><h3>Comprobantes sin postear</h3><div class="valor">${estado.comprobantesSinPostear}</div>
        <div class="nota">Deben postearse antes del cierre mensual</div></div>
      <div class="tarjeta"><h3>Cierre mensual</h3><div class="valor">${cierre.cuadrado ? 'Listo' : 'Pendiente'}</div>
        <div class="nota">${cierre.cuadrado ? 'Sin comprobantes pendientes y modulos cerrados' : 'Revise comprobantes y cierres de modulos'}</div></div>
      <div class="tarjeta"><h3>Estados financieros</h3><div class="valor">${cierre.estadosEmitidos ? 'Emitidos' : 'Pendientes'}</div>
        <div class="nota">Requeridos para el cierre anual</div></div>
    </div>
    <div class="panel">
      <div class="panel-cab"><h2>Accesos rapidos</h2></div>
      <div class="panel-cuerpo acciones">
        <button class="btn" onclick="navegar('comprobantes');abrirNuevoComprobante()">Nuevo comprobante</button>
        <button class="btn sec" onclick="navegar('balance')">Balance de comprobacion</button>
        <button class="btn sec" onclick="navegar('reportes')">Reportes</button>
        <button class="btn sec" onclick="navegar('cierres')">Cierres</button>
        <button class="btn sec" onclick="navegar('auditoria')">Salvas y auditoria</button>
      </div>
    </div>
    <div class="panel">
      <div class="panel-cab"><h2>Modulos pendientes de cierre</h2><div>${modulos}</div></div>
      <div class="panel-cab"><h2>Ultimos procesos</h2></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Fecha</th><th>Usuario</th><th>Proceso</th><th>Detalle</th></tr></thead>
      <tbody>${filas || '<tr><td colspan="4" class="vacio">Sin procesos registrados</td></tr>'}</tbody></table></div>
    </div>`;
};

/* ---------- Comprobantes ---------- */
vistas.comprobantes = async () => {
  const p = state.periodo;
  const ejercicio = state.filtro.ejercicio || p.ejercicio;
  const mes = state.filtro.mes || p.mes;
  const lista = await api('GET', '/comprobantes?ejercicio=' + ejercicio + '&mes=' + mes +
    (state.filtro.estado ? '&estado=' + state.filtro.estado : ''));
  state.comprobantes = lista;
  const filas = lista.map(c => `<tr>
    <td>${esc(c.numero === null ? '(sin numero)' : String(c.numero).padStart(6, '0'))}</td>
    <td>${esc(c.fecha)}</td><td>${esc(c.tipo)}</td><td>${esc(c.documento)}</td>
    <td>${esc(c.descripcion)}</td><td class="num">${fmt(c.totalDebe)}</td>
    <td class="num">${fmt(c.totalHaber)}</td>
    <td><span class="estado ${esc(c.estado)}">${esc(c.estado)}</span></td>
    <td class="acciones">
      <button class="btn sec pequeno" onclick="verComprobante(${c.id})">Ver</button>
      ${c.estado !== 'POSTEADO' ? `<button class="btn pequeno" onclick="postearComprobante(${c.id})">Postear</button>
        <button class="btn peligro pequeno" onclick="borrarComprobante(${c.id})">Borrar</button>` : ''}
      <button class="btn sec pequeno" onclick="imprimirRegistro(${c.id})">Registro</button>
    </td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel">
      <div class="panel-cab"><h2>Comprobantes del periodo</h2>
        <div class="acciones">
          <select id="f-mes" class="btn sec">${MESES.map((m, i) => `<option value="${i + 1}" ${i + 1 === mes ? 'selected' : ''}>${m}</option>`).join('')}</select>
          <select id="f-estado" class="btn sec">
            <option value="">Todos los estados</option>
            ${['CUADRADO', 'DESCUADRADO', 'POSTEADO'].map(e => `<option ${e === state.filtro.estado ? 'selected' : ''}>${e}</option>`).join('')}
          </select>
          <button class="btn sec" onclick="filtrarComprobantes()">Filtrar</button>
          <button class="btn" onclick="abrirNuevoComprobante()">Nuevo comprobante</button>
        </div></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Numero</th><th>Fecha</th><th>Tipo</th><th>Documento</th>
        <th>Descripcion</th><th class="num">Debe</th><th class="num">Haber</th><th>Estado</th><th>Acciones</th></tr></thead>
        <tbody>${filas || '<tr><td colspan="9" class="vacio">No hay comprobantes en el periodo</td></tr>'}</tbody></table></div>
    </div>`;
};

window.filtrarComprobantes = () => {
  state.filtro.mes = Number($('#f-mes').value);
  state.filtro.estado = $('#f-estado').value;
  navegar('comprobantes');
};

window.abrirNuevoComprobante = () => {
  const p = state.periodo;
  abrirModal('Nuevo comprobante de operaciones', `
    <div class="campos">
      <div class="campo"><label>Fecha</label><input id="c-fecha" type="date" value="${hoy()}"></div>
      <div class="campo"><label>Tipo</label><select id="c-tipo">${['OPERACION', 'APERTURA', 'CIERRE', 'DEPRECIACION', 'NOMINA', 'INVENTARIO', 'COBRO', 'PAGO', 'FACTURA', 'RECTIFICATIVO'].map(t => `<option>${t}</option>`).join('')}</select></div>
      <div class="campo"><label>Documento primario</label><input id="c-documento" placeholder="Numero obligatorio"></div>
      <div class="campo"><label>Moneda</label><select id="c-moneda">${opcionesMonedas('CUP')}</select></div>
      <div class="campo" style="grid-column: span 2"><label>Descripcion</label><input id="c-descripcion" placeholder="Detalle de la operacion"></div>
    </div>
    <div class="tabla-envoltura"><table class="partidas"><thead><tr><th style="width:16%">Cuenta</th><th>Detalle</th>
      <th style="width:14%">Debito</th><th style="width:14%">Credito</th><th style="width:4%"></th></tr></thead>
      <tbody id="c-partidas"></tbody></table></div>
    <div class="acciones" style="margin-top:8px"><button class="btn sec pequeno" onclick="agregarPartida()">+ Agregar partida</button></div>
    <div class="totales"><span>Debitos: <b id="c-total-debe">0,00</b></span><span>Creditos: <b id="c-total-haber">0,00</b></span>
      <span id="c-diferencia" class="descuadre">Diferencia: 0,00</span></div>
    <div class="acciones" style="justify-content:flex-end;margin-top:12px">
      <button class="btn sec" onclick="cerrarModal()">Cancelar</button>
      <button class="btn" onclick="guardarComprobante()">Guardar comprobante</button></div>
    <div class="detalle" style="margin-top:10px">Periodo vigente: ${MESES[p.mes - 1]} ${p.ejercicio}. El documento primario es obligatorio.</div>`);
  agregarPartida();
  agregarPartida();
};

window.agregarPartida = () => {
  const tbody = $('#c-partidas');
  if (!tbody) return;
  const fila = document.createElement('tr');
  fila.innerHTML = `<td><select onchange="recalcularComprobante()">${opcionesCuentas('')}</select></td>
    <td><input placeholder="Detalle de la partida" oninput="recalcularComprobante()"></td>
    <td><input type="number" step="0.01" min="0" value="" class="num" oninput="recalcularComprobante()"></td>
    <td><input type="number" step="0.01" min="0" value="" class="num" oninput="recalcularComprobante()"></td>
    <td><button class="btn peligro pequeno" onclick="this.closest('tr').remove();recalcularComprobante()">&times;</button></td>`;
  tbody.appendChild(fila);
};

window.recalcularComprobante = () => {
  let debe = 0, haber = 0;
  document.querySelectorAll('#c-partidas tr').forEach(tr => {
    const campos = tr.querySelectorAll('input[type=number]');
    debe += Number(campos[0].value || 0);
    haber += Number(campos[1].value || 0);
  });
  const dif = Math.round((debe - haber) * 100) / 100;
  $('#c-total-debe').textContent = fmt(debe);
  $('#c-total-haber').textContent = fmt(haber);
  const d = $('#c-diferencia');
  d.textContent = 'Diferencia: ' + fmt(dif);
  d.className = dif === 0 ? '' : 'descuadre';
};

window.guardarComprobante = async () => {
  try {
    const partidas = [];
    document.querySelectorAll('#c-partidas tr').forEach(tr => {
      const cuenta = tr.querySelector('select').value;
      const detalle = tr.querySelectorAll('input')[0].value;
      const debe = Number(tr.querySelectorAll('input')[1].value || 0);
      const haber = Number(tr.querySelectorAll('input')[2].value || 0);
      if (cuenta && (debe || haber)) partidas.push({ cuenta, descripcion: detalle, debe, haber });
    });
    const c = await api('POST', '/comprobantes', {
      fecha: $('#c-fecha').value, tipo: $('#c-tipo').value, documento: $('#c-documento').value,
      descripcion: $('#c-descripcion').value, moneda: $('#c-moneda').value, partidas
    });
    cerrarModal();
    toast('Comprobante guardado (' + c.estado + '). Diferencia ' + fmt(c.totalDebe - c.totalHaber), 'ok');
    navegar('comprobantes');
  } catch (e) { toast(e.message, 'error'); }
};

window.verComprobante = async (id) => {
  try {
    const c = await api('GET', '/comprobantes/' + id);
    const filas = c.partidas.map(p => `<tr><td>${esc(p.cuenta)}</td><td>${esc(p.descripcion)}</td>
      <td class="num">${fmt(p.debeCup)}</td><td class="num">${fmt(p.haberCup)}</td></tr>`).join('');
    abrirModal('Comprobante ' + (c.numero === null ? '(sin numero)' : c.numero), `
      <div class="campos">
        <div class="campo"><label>Fecha</label><div>${esc(c.fecha)}</div></div>
        <div class="campo"><label>Tipo</label><div>${esc(c.tipo)}</div></div>
        <div class="campo"><label>Documento</label><div>${esc(c.documento)}</div></div>
        <div class="campo"><label>Estado</label><div><span class="estado ${esc(c.estado)}">${esc(c.estado)}</span></div></div>
        <div class="campo"><label>Moneda / tasa</label><div>${esc(c.moneda)} / ${esc(c.tasa)}</div></div>
        <div class="campo"><label>Descripcion</label><div>${esc(c.descripcion)}</div></div>
      </div>
      <div class="tabla-envoltura"><table><thead><tr><th>Cuenta</th><th>Detalle</th><th class="num">Debe CUP</th><th class="num">Haber CUP</th></tr></thead>
      <tbody>${filas}</tbody><tfoot><tr><th colspan="2">Totales</th><th class="num">${fmt(c.totalDebe)}</th><th class="num">${fmt(c.totalHaber)}</th></tr></tfoot></table></div>
      <div class="acciones" style="justify-content:flex-end;margin-top:12px">
        ${c.estado !== 'POSTEADO' ? `<button class="btn" onclick="postearComprobante(${c.id})">Postear al Mayor</button>` : ''}
        <button class="btn sec" onclick="imprimirRegistro(${c.id})">Imprimir registro</button>
        <button class="btn sec" onclick="cerrarModal()">Cerrar</button></div>`);
  } catch (e) { toast(e.message, 'error'); }
};

window.postearComprobante = async (id) => {
  if (!confirm('El posteo asigna numero consecutivo y traslada el comprobante al Mayor. Continuar?')) return;
  try {
    const c = await api('POST', '/comprobantes/' + id + '/postear');
    toast('Comprobante posteado con numero ' + c.numero, 'ok');
    cerrarModal();
    navegar('comprobantes');
  } catch (e) { toast(e.message, 'error'); }
};

window.borrarComprobante = async (id) => {
  if (!confirm('Borrar el comprobante no posteado?')) return;
  try {
    await api('DELETE', '/comprobantes/' + id);
    toast('Comprobante eliminado', 'ok');
    navegar('comprobantes');
  } catch (e) { toast(e.message, 'error'); }
};

window.imprimirRegistro = async (id) => {
  try {
    const r = await api('GET', '/comprobantes/' + id + '/registro');
    const ventana = window.open('', '_blank');
    ventana.document.write('<pre style="font-family:Consolas,monospace;font-size:12px">' + esc(r.texto) + '</pre>');
    ventana.document.close();
    ventana.print();
  } catch (e) { toast(e.message, 'error'); }
};

/* ---------- Mayor y balance ---------- */
vistas.mayor = async () => {
  const p = state.periodo;
  const cuentas = state.cuentas.map(c => `<option value="${esc(c.codigo)}">${esc(c.codigo)} - ${esc(c.nombre)}</option>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Consulta al Mayor</h2></div>
      <div class="panel-cuerpo">
        <div class="campos">
          <div class="campo"><label>Cuenta</label><select id="m-cuenta">${cuentas}</select></div>
          <div class="campo"><label>Mes</label><select id="m-mes">${MESES.map((m, i) => `<option value="${i + 1}" ${i + 1 === p.mes ? 'selected' : ''}>${m}</option>`).join('')}</select></div>
          <div class="campo"><label>&nbsp;</label><button class="btn" onclick="consultarMayor()">Consultar</button></div>
        </div>
        <div id="m-resultado"></div>
      </div></div>`;
  consultarMayor();
};

window.consultarMayor = async () => {
  try {
    const cuenta = $('#m-cuenta').value;
    const mes = $('#m-mes').value;
    const m = await api('GET', '/mayor?cuenta=' + encodeURIComponent(cuenta) + '&ejercicio=' + state.periodo.ejercicio + '&mes=' + mes);
    const filas = m.meses.map(x => `<tr><td>${MESES[x.mes - 1]}</td><td class="num">${fmt(x.debe)}</td>
      <td class="num">${fmt(x.haber)}</td><td class="num">${fmt(x.saldo)}</td></tr>`).join('');
    $('#m-resultado').innerHTML = `<div class="detalle" style="margin-bottom:8px">${esc(m.cuenta)} - ${esc(m.nombre)}</div>
      <div class="tabla-envoltura"><table><thead><tr><th>Mes</th><th class="num">Debe</th><th class="num">Haber</th><th class="num">Saldo</th></tr></thead>
      <tbody><tr><td><b>Saldo inicial</b></td><td></td><td></td><td class="num"><b>${fmt(m.saldoInicial)}</b></td></tr>
      ${filas}</tbody><tfoot><tr><th>Saldo hasta la fecha</th><th></th><th></th><th class="num">${fmt(m.saldoHastaFecha)}</th></tr></tfoot></table></div>
      <div class="acciones" style="margin-top:10px"><button class="btn sec" onclick="verReporte('mayor','&cuenta='+encodeURIComponent('${esc(cuenta)}'))">Ver reporte imprimible</button></div>`;
  } catch (e) { $('#m-resultado').innerHTML = '<div class="aviso error">' + esc(e.message) + '</div>'; }
};

vistas.balance = async () => {
  try {
    const b = await api('GET', '/balance?ejercicio=' + state.periodo.ejercicio + '&mes=' + state.periodo.mes);
    const filas = b.filas.map(f => `<tr><td>${esc(f.cuenta)}</td><td>${esc(f.nombre)}</td>
      <td class="num">${fmt(f.saldoInicial)}</td><td class="num">${fmt(f.debe)}</td>
      <td class="num">${fmt(f.haber)}</td><td class="num">${fmt(f.saldoFinal)}</td></tr>`).join('');
    $('#contenido').innerHTML = `
      <div class="panel"><div class="panel-cab"><h2>Balance de comprobacion al mes ${state.periodo.mes}/${state.periodo.ejercicio}</h2>
        <div class="acciones"><button class="btn sec" onclick="verReporte('comprobacion')">Ver reporte</button>
        <button class="btn sec" onclick="guardarReporte('comprobacion')">Guardar</button></div></div>
        <div class="tabla-envoltura"><table><thead><tr><th>Cuenta</th><th>Nombre</th><th class="num">Saldo inicial</th>
          <th class="num">Debe</th><th class="num">Haber</th><th class="num">Saldo final</th></tr></thead>
          <tbody>${filas || '<tr><td colspan="6" class="vacio">Sin movimientos</td></tr>'}</tbody>
          <tfoot><tr><th colspan="2">Totales</th><th class="num">${fmt(b.totalSaldoInicial)}</th>
          <th class="num">${fmt(b.totalDebe)}</th><th class="num">${fmt(b.totalHaber)}</th>
          <th class="num">${fmt(b.totalSaldoFinal)}</th></tr></tfoot></table></div>
        <div class="panel-cuerpo"><div class="aviso ${b.cuadrado ? 'ok' : 'error'}">${b.cuadrado
          ? 'El balance de comprobacion esta cuadrado.'
          : 'ATENCION: el balance de comprobacion NO esta cuadrado.'}</div></div></div>`;
  } catch (e) {
    $('#contenido').innerHTML = '<div class="aviso error">' + esc(e.message) + '</div>';
  }
};
/* ---------- Apertura de saldos ---------- */
vistas.apertura = async () => {
  const p = state.periodo;
  const est = await api('GET', '/apertura?ejercicio=' + p.ejercicio);
  const bloqueo = est.existe ? '<div class="aviso">La apertura del ejercicio ya fue registrada (' + esc(est.estado) + ').</div>' : '';
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Apertura de saldos del ejercicio ${p.ejercicio}</h2>
      <div class="acciones"><button class="btn sec" onclick="cerrarApertura()" ${est.existe ? '' : 'disabled'}>Cerrar apertura</button></div></div>
      <div class="panel-cuerpo">${bloqueo}
        <p class="detalle">Registre los saldos provenientes de un Balance de Comprobacion. La apertura solo se cierra cuando el balance que genera esta cuadrado.</p>
        <div class="tabla-envoltura"><table class="partidas"><thead><tr><th style="width:18%">Cuenta</th><th>Detalle</th>
          <th style="width:15%">Debito</th><th style="width:15%">Credito</th><th style="width:4%"></th></tr></thead>
          <tbody id="a-partidas"></tbody></table></div>
        <div class="acciones" style="margin-top:8px"><button class="btn sec pequeno" onclick="agregarPartidaApertura()">+ Agregar cuenta</button></div>
        <div class="totales"><span>Debitos: <b id="a-debe">0,00</b></span><span>Creditos: <b id="a-haber">0,00</b></span>
          <span id="a-dif">Diferencia: 0,00</span></div>
        <div class="acciones" style="justify-content:flex-end;margin-top:10px">
          <button class="btn" onclick="guardarApertura()">Registrar apertura</button></div>
      </div></div>`;
  agregarPartidaApertura(); agregarPartidaApertura();
};

window.agregarPartidaApertura = () => {
  const tbody = $('#a-partidas'); if (!tbody) return;
  const tr = document.createElement('tr');
  tr.innerHTML = `<td><select onchange="recalcularApertura()">${opcionesCuentas('')}</select></td>
    <td><input placeholder="Detalle" oninput="recalcularApertura()"></td>
    <td><input type="number" step="0.01" min="0" class="num" oninput="recalcularApertura()"></td>
    <td><input type="number" step="0.01" min="0" class="num" oninput="recalcularApertura()"></td>
    <td><button class="btn peligro pequeno" onclick="this.closest('tr').remove();recalcularApertura()">&times;</button></td>`;
  tbody.appendChild(tr);
};

window.recalcularApertura = () => {
  let debe = 0, haber = 0;
  document.querySelectorAll('#a-partidas tr').forEach(tr => {
    const c = tr.querySelectorAll('input[type=number]');
    debe += Number(c[0].value || 0); haber += Number(c[1].value || 0);
  });
  const dif = Math.round((debe - haber) * 100) / 100;
  $('#a-debe').textContent = fmt(debe); $('#a-haber').textContent = fmt(haber);
  $('#a-dif').textContent = 'Diferencia: ' + fmt(dif);
  $('#a-dif').className = dif === 0 ? '' : 'descuadre';
};

window.guardarApertura = async () => {
  try {
    const saldos = [];
    document.querySelectorAll('#a-partidas tr').forEach(tr => {
      const cuenta = tr.querySelector('select').value;
      const descripcion = tr.querySelectorAll('input')[0].value;
      const debe = Number(tr.querySelectorAll('input')[1].value || 0);
      const haber = Number(tr.querySelectorAll('input')[2].value || 0);
      if (cuenta && (debe || haber)) saldos.push({ cuenta, descripcion, debe, haber });
    });
    await api('POST', '/apertura', { ejercicio: state.periodo.ejercicio, saldos });
    toast('Apertura registrada. Puede cerrarla cuando el balance este cuadrado.', 'ok');
    navegar('apertura');
  } catch (e) { toast(e.message, 'error'); }
};

window.cerrarApertura = async () => {
  if (!confirm('Cerrar la apertura de saldos? No se podran incorporar mas saldos por esta via.')) return;
  try {
    await api('POST', '/apertura/cerrar', { ejercicio: state.periodo.ejercicio });
    toast('Apertura cerrada', 'ok'); navegar('apertura');
  } catch (e) { toast(e.message, 'error'); }
};

/* ---------- Cierres ---------- */
vistas.cierres = async () => {
  const p = state.periodo;
  const e = await api('GET', '/cierres/estado?ejercicio=' + p.ejercicio + '&mes=' + p.mes);
  const modulos = ['CAJA', 'INVENTARIO', 'COBROS', 'FACTURACION', 'ACTIVOS', 'NOMINAS'];
  const pendientes = e.modulosPendientes || [];
  const filasMod = modulos.map(m => `<tr><td>${m}</td><td>${pendientes.includes(m)
    ? '<span class="estado PENDIENTE">Pendiente</span>' : '<span class="estado POSTEADO">Cerrado</span>'}</td>
    <td class="acciones">${pendientes.includes(m) ? `<button class="btn pequeno" onclick="cerrarModulo('${m}')">Cerrar modulo</button>` : ''}</td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="tarjetas">
      <div class="tarjeta"><h3>Comprobantes sin postear</h3><div class="valor">${e.comprobantesSinPostear}</div></div>
      <div class="tarjeta"><h3>Modulos pendientes</h3><div class="valor">${pendientes.length}</div></div>
      <div class="tarjeta"><h3>Cuentas nominales</h3><div class="valor">${e.nominalesCerradas ? 'Cerradas' : 'Abiertas'}</div></div>
      <div class="tarjeta"><h3>Estados financieros</h3><div class="valor">${e.estadosEmitidos ? 'Emitidos' : 'Pendientes'}</div></div>
    </div>
    <div class="panel"><div class="panel-cab"><h2>Cierre de modulos del periodo ${p.mes}/${p.ejercicio}</h2></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Modulo</th><th>Estado</th><th>Accion</th></tr></thead><tbody>${filasMod}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Procesos de cierre</h2></div>
      <div class="panel-cuerpo acciones">
        <button class="btn" onclick="cerrarMes()">Cerrar mes</button>
        <button class="btn sec" onclick="emitirEstado('BALANCE GENERAL')">Emitir Balance General</button>
        <button class="btn sec" onclick="emitirEstado('ESTADO DE RESULTADOS')">Emitir Estado de Resultados</button>
        <button class="btn sec" onclick="cerrarNominales()">Cerrar cuentas nominales</button>
        <button class="btn peligro" onclick="cerrarAnio()">Cerrar ejercicio ${p.ejercicio}</button>
      </div>
      <div class="panel-cuerpo"><div class="aviso">El cierre mensual exige: comprobantes posteados, todos los modulos cerrados y una salva previa.
        El cierre anual exige ademas el cierre de las cuentas nominales y la emision de los estados financieros.</div></div></div>`;
};

window.cerrarModulo = async (modulo) => {
  try {
    await api('POST', '/cierres/modulo', { modulo, ejercicio: state.periodo.ejercicio, mes: state.periodo.mes });
    toast('Modulo ' + modulo + ' cerrado', 'ok'); navegar('cierres');
  } catch (e) { toast(e.message, 'error'); }
};

window.cerrarMes = async () => {
  try {
    await api('POST', '/cierres/mensual', { confirmar: false });
    toast('Cierre mensual ejecutado', 'ok'); navegar('cierres');
  } catch (e) {
    if (e.status === 409 && confirm(e.message)) {
      try {
        await api('POST', '/cierres/mensual', { confirmar: true });
        toast('Cierre mensual ejecutado con salva previa', 'ok');
        await iniciar();
      } catch (err) { toast(err.message, 'error'); }
    } else if (e.status !== 409) toast(e.message, 'error');
  }
};

window.cerrarNominales = async () => {
  if (!confirm('Cerrar las cuentas nominales del ejercicio ' + state.periodo.ejercicio + '?')) return;
  try {
    const c = await api('POST', '/cierres/nominales', { ejercicio: state.periodo.ejercicio });
    toast('Cuentas nominales cerradas con el comprobante ' + c.numero, 'ok'); navegar('cierres');
  } catch (e) { toast(e.message, 'error'); }
};

window.cerrarAnio = async () => {
  const ejercicio = state.periodo.ejercicio;
  try {
    await api('POST', '/cierres/anual', { ejercicio, confirmar: false });
    toast('Cierre anual ejecutado', 'ok'); await iniciar();
  } catch (e) {
    if (e.status === 409 && confirm(e.message)) {
      try {
        await api('POST', '/cierres/anual', { ejercicio, confirmar: true });
        toast('Cierre anual ejecutado con salva previa', 'ok');
        await iniciar();
      } catch (err) { toast(err.message, 'error'); }
    } else if (e.status !== 409) toast(e.message, 'error');
  }
};

window.emitirEstado = async (modelo) => {
  try {
    const r = await api('POST', '/estados', { ejercicio: state.periodo.ejercicio, mes: state.periodo.mes, modelo });
    state.ultimoReporte = r.texto;
    abrirModal(modelo, '<div class="reporte">' + esc(r.texto) + '</div>' +
      '<div class="acciones" style="justify-content:flex-end;margin-top:12px"><button class="btn sec" onclick="imprimirTexto()">Imprimir</button></div>');
  } catch (e) { toast(e.message, 'error'); }
};

/* ---------- Caja y banco ---------- */
vistas.caja = async () => {
  const cuentas = await api('GET', '/caja/cuentas');
  state.cuentasBanco = cuentas;
  const filas = cuentas.map(c => `<tr><td>${esc(c.banco)}</td><td>${esc(c.numero)}</td><td>${esc(c.moneda)}</td>
    <td>${esc(c.cuentaContable)} - ${esc(nombreCuenta(c.cuentaContable))}</td><td class="num">${fmt(c.saldoInicial)}</td></tr>`).join('');
  const opciones = cuentas.map(c => `<option value="${c.id}">${esc(c.banco)} ${esc(c.numero)}</option>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Cuentas bancarias</h2>
      <button class="btn" onclick="formCuentaBanco()">Nueva cuenta</button></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Banco</th><th>Numero</th><th>Moneda</th><th>Cuenta contable</th><th class="num">Saldo inicial</th></tr></thead>
      <tbody>${filas || '<tr><td colspan="5" class="vacio">Sin cuentas bancarias</td></tr>'}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Movimientos de efectivo</h2>
      <div class="acciones"><select id="cj-cuenta" class="btn sec">${opciones}</select>
      <button class="btn sec" onclick="cargarMovimientosCaja()">Ver movimientos</button>
      <button class="btn" onclick="formMovimientoCaja()">Registrar movimiento</button></div></div>
      <div id="cj-movimientos" class="tabla-envoltura"></div></div>
    <div class="panel"><div class="panel-cab"><h2>Conciliacion bancaria</h2>
      <button class="btn sec" onclick="formConciliacion()">Conciliar</button></div>
      <div class="panel-cuerpo detalle">Seleccione los movimientos conciliados y registre el saldo del estado de cuenta.</div></div>
    <div class="panel"><div class="panel-cab"><h2>Flujo de caja</h2>
      <button class="btn sec" onclick="verReporte('flujo-caja')">Ver reporte</button></div></div>`;
  if (cuentas.length) cargarMovimientosCaja();
};

window.formCuentaBanco = () => {
  abrirModal('Nueva cuenta bancaria', `<div class="campos">
    <div class="campo"><label>Banco</label><input id="cb-banco"></div>
    <div class="campo"><label>Numero de cuenta</label><input id="cb-numero"></div>
    <div class="campo"><label>Moneda</label><select id="cb-moneda">${opcionesMonedas('CUP')}</select></div>
    <div class="campo"><label>Cuenta contable</label><select id="cb-cuenta">${opcionesCuentas('102')}</select></div>
    <div class="campo"><label>Saldo inicial</label><input id="cb-saldo" type="number" step="0.01" value="0"></div></div>
    <div class="acciones" style="justify-content:flex-end"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarCuentaBanco()">Guardar</button></div>`);
};
window.guardarCuentaBanco = async () => {
  try {
    await api('POST', '/caja/cuentas', { banco: $('#cb-banco').value, numero: $('#cb-numero').value,
      moneda: $('#cb-moneda').value, cuentaContable: $('#cb-cuenta').value, saldoInicial: Number($('#cb-saldo').value || 0) });
    cerrarModal(); toast('Cuenta bancaria creada', 'ok'); navegar('caja');
  } catch (e) { toast(e.message, 'error'); }
};

window.cargarMovimientosCaja = async () => {
  const cuenta = $('#cj-cuenta').value; if (!cuenta) return;
  try {
    const movs = await api('GET', '/caja/movimientos?cuenta=' + cuenta);
    state.movimientosBanco = movs;
    const filas = movs.map(m => `<tr><td>${esc(m.fecha)}</td><td>${esc(m.referencia)}</td><td>${esc(m.descripcion)}</td>
      <td>${esc(m.tipo)}</td><td class="num">${fmt(m.importe)}</td>
      <td>${m.conciliado ? 'Si' : 'No'}</td></tr>`).join('');
    $('#cj-movimientos').innerHTML = `<table><thead><tr><th>Fecha</th><th>Referencia</th><th>Descripcion</th><th>Tipo</th><th class="num">Importe</th><th>Conciliado</th></tr></thead>
      <tbody>${filas || '<tr><td colspan="6" class="vacio">Sin movimientos</td></tr>'}</tbody></table>`;
  } catch (e) { toast(e.message, 'error'); }
};

window.formMovimientoCaja = () => {
  abrirModal('Registrar movimiento de caja o banco', `<div class="campos">
    <div class="campo"><label>Cuenta bancaria</label><select id="mv-cuenta">${(state.cuentasBanco || []).map(c => `<option value="${c.id}">${esc(c.banco)} ${esc(c.numero)}</option>`).join('')}</select></div>
    <div class="campo"><label>Fecha</label><input id="mv-fecha" type="date" value="${hoy()}"></div>
    <div class="campo"><label>Tipo</label><select id="mv-tipo"><option>INGRESO</option><option>EGRESO</option></select></div>
    <div class="campo"><label>Importe</label><input id="mv-importe" type="number" step="0.01" min="0"></div>
    <div class="campo"><label>Referencia</label><input id="mv-referencia"></div>
    <div class="campo"><label>Contrapartida</label><select id="mv-contra">${opcionesCuentas('503')}</select></div>
    <div class="campo" style="grid-column: span 2"><label>Descripcion</label><input id="mv-descripcion"></div></div>
    <div class="acciones" style="justify-content:flex-end"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarMovimientoCaja()">Registrar</button></div>`);
};
window.guardarMovimientoCaja = async () => {
  try {
    await api('POST', '/caja/movimientos', { cuentaId: Number($('#mv-cuenta').value), fecha: $('#mv-fecha').value,
      referencia: $('#mv-referencia').value, descripcion: $('#mv-descripcion').value, tipo: $('#mv-tipo').value,
      importe: Number($('#mv-importe').value), contrapartida: $('#mv-contra').value });
    cerrarModal(); toast('Movimiento registrado y contabilizado', 'ok'); navegar('caja');
  } catch (e) { toast(e.message, 'error'); }
};

window.formConciliacion = async () => {
  const cuenta = $('#cj-cuenta').value;
  const movs = await api('GET', '/caja/movimientos?cuenta=' + cuenta);
  const filas = movs.filter(m => !m.conciliado).map(m => `<tr><td><input type="checkbox" value="${m.id}"></td>
    <td>${esc(m.fecha)}</td><td>${esc(m.referencia)}</td><td>${esc(m.tipo)}</td><td class="num">${fmt(m.importe)}</td></tr>`).join('');
  abrirModal('Conciliacion bancaria', `<div class="campos">
    <div class="campo"><label>Fecha</label><input id="cc-fecha" type="date" value="${hoy()}"></div>
    <div class="campo"><label>Saldo segun banco</label><input id="cc-saldo" type="number" step="0.01"></div></div>
    <div class="tabla-envoltura"><table><thead><tr><th></th><th>Fecha</th><th>Referencia</th><th>Tipo</th><th class="num">Importe</th></tr></thead>
    <tbody>${filas || '<tr><td colspan="5" class="vacio">No hay movimientos pendientes de conciliar</td></tr>'}</tbody></table></div>
    <div class="acciones" style="justify-content:flex-end;margin-top:12px"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarConciliacion()">Conciliar</button></div>`);
};
window.guardarConciliacion = async () => {
  try {
    const ids = Array.from(document.querySelectorAll('#modal-cuerpo input[type=checkbox]:checked')).map(c => Number(c.value));
    const r = await api('POST', '/caja/conciliaciones', { cuentaId: Number($('#cj-cuenta').value),
      fecha: $('#cc-fecha').value, saldoBanco: Number($('#cc-saldo').value), movimientos: ids });
    cerrarModal();
    toast('Conciliacion ' + r.estado + '. Banco ' + fmt(r.saldoBanco) + ' / libros ' + fmt(r.saldoLibros), r.estado === 'CUADRADA' ? 'ok' : '');
    navegar('caja');
  } catch (e) { toast(e.message, 'error'); }
};

/* ---------- Inventario ---------- */
vistas.inventario = async () => {
  const [almacenes, productos] = await Promise.all([api('GET', '/inventario/almacenes'), api('GET', '/inventario/productos')]);
  state.almacenes = almacenes; state.productos = productos;
  const filasAlm = almacenes.map(a => `<tr><td>${esc(a.codigo)}</td><td>${esc(a.nombre)}</td>
    <td><span class="estado ${esc(a.estado)}">${esc(a.estado)}</span></td>
    <td>${a.estado === 'EN_APERTURA' ? `<button class="btn pequeno" onclick="cerrarAperturaAlmacen('${esc(a.codigo)}')">Cerrar apertura</button>` : ''}</td></tr>`).join('');
  const filasProd = productos.map(p => `<tr><td>${esc(p.codigo)}</td><td>${esc(p.nombre)}</td><td>${esc(p.unidad)}</td>
    <td>${esc(p.almacen)}</td><td class="num">${fmt(p.existencia)}</td><td class="num">${fmt(p.precioUnitario)}</td>
    <td class="num">${fmt(p.importe)}</td><td>${esc(p.cuentaInventario)}</td>
    <td><button class="btn sec pequeno" onclick="verSubmayor('${esc(p.codigo)}')">Submayor</button></td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Almacenes</h2><button class="btn" onclick="formAlmacen()">Nuevo almacen</button></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Codigo</th><th>Nombre</th><th>Estado</th><th></th></tr></thead><tbody>${filasAlm || '<tr><td colspan="4" class="vacio">Sin almacenes</td></tr>'}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Productos y existencias</h2>
      <div class="acciones"><button class="btn sec" onclick="formProducto()">Nuevo producto</button>
      <button class="btn" onclick="formLote()">Capturar movimiento</button></div></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Codigo</th><th>Nombre</th><th>Unidad</th><th>Almacen</th>
        <th class="num">Existencia</th><th class="num">Precio</th><th class="num">Importe</th><th>Cuenta</th><th></th></tr></thead>
        <tbody>${filasProd || '<tr><td colspan="9" class="vacio">Sin productos</td></tr>'}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Reportes de inventario</h2></div>
      <div class="panel-cuerpo acciones">
        <button class="btn sec" onclick="verReporte('inventario-productos')">Productos</button>
        <button class="btn sec" onclick="verReporte('inventario-saldos')">Saldos</button>
        <button class="btn sec" onclick="verReporte('inventario-ociosos')">Ociosos</button>
        <button class="btn sec" onclick="verReporte('inventario-lento')">Lento movimiento</button>
        <button class="btn sec" onclick="verReporte('inventario-conteo')">Conteo 100%</button>
      </div></div>`;
};

window.formAlmacen = () => {
  abrirModal('Nuevo almacen', `<div class="campos"><div class="campo"><label>Codigo</label><input id="al-codigo"></div>
    <div class="campo"><label>Nombre</label><input id="al-nombre"></div></div>
    <div class="acciones" style="justify-content:flex-end"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarAlmacen()">Crear</button></div>`);
};
window.guardarAlmacen = async () => {
  try {
    await api('POST', '/inventario/almacenes', { codigo: $('#al-codigo').value, nombre: $('#al-nombre').value });
    cerrarModal(); toast('Almacen creado en apertura', 'ok'); navegar('inventario');
  } catch (e) { toast(e.message, 'error'); }
};
window.cerrarAperturaAlmacen = async (codigo) => {
  if (!confirm('Cerrar la apertura del almacen ' + codigo + '? No se admitiran nuevos productos.')) return;
  try { await api('POST', '/inventario/almacenes/' + encodeURIComponent(codigo) + '/cerrar-apertura');
    toast('Apertura cerrada', 'ok'); navegar('inventario'); } catch (e) { toast(e.message, 'error'); }
};

window.formProducto = () => {
  const alm = (state.almacenes || []).filter(a => a.estado === 'EN_APERTURA');
  abrirModal('Nuevo producto', `<div class="campos">
    <div class="campo"><label>Codigo</label><input id="pr-codigo"></div>
    <div class="campo"><label>Nombre</label><input id="pr-nombre"></div>
    <div class="campo"><label>Unidad</label><input id="pr-unidad" value="UND"></div>
    <div class="campo"><label>Almacen en apertura</label><select id="pr-almacen">${alm.map(a => `<option value="${esc(a.codigo)}">${esc(a.codigo)} - ${esc(a.nombre)}</option>`).join('')}</select></div>
    <div class="campo"><label>Cuenta de inventario</label><select id="pr-cuenta">${opcionesCuentas('111')}</select></div>
    <div class="campo"><label>Cantidad inicial</label><input id="pr-cantidad" type="number" step="0.001" value="0"></div>
    <div class="campo"><label>Importe inicial</label><input id="pr-importe" type="number" step="0.01" value="0"></div></div>
    <div class="acciones" style="justify-content:flex-end"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarProducto()">Crear producto</button></div>`);
};
window.guardarProducto = async () => {
  try {
    await api('POST', '/inventario/productos', { codigo: $('#pr-codigo').value, nombre: $('#pr-nombre').value,
      unidad: $('#pr-unidad').value, almacen: $('#pr-almacen').value, cuentaInventario: $('#pr-cuenta').value });
    const cantidad = Number($('#pr-cantidad').value || 0), importe = Number($('#pr-importe').value || 0);
    if (cantidad > 0 || importe > 0) {
      await api('POST', '/inventario/apertura', { producto: $('#pr-codigo').value, cantidad, importe });
    }
    cerrarModal(); toast('Producto creado', 'ok'); navegar('inventario');
  } catch (e) { toast(e.message, 'error'); }
};

window.formLote = () => {
  const prods = state.productos || [];
  abrirModal('Capturar movimiento de inventario', `<div class="campos">
    <div class="campo"><label>Tipo</label><select id="lt-tipo"><option>ENTRADA</option><option>SALIDA</option><option>TRANSFERENCIA</option></select></div>
    <div class="campo"><label>Fecha</label><input id="lt-fecha" type="date" value="${hoy()}"></div>
    <div class="campo"><label>Producto</label><select id="lt-producto">${prods.map(p => `<option value="${esc(p.codigo)}">${esc(p.codigo)} - ${esc(p.nombre)}</option>`).join('')}</select></div>
    <div class="campo"><label>Cantidad</label><input id="lt-cantidad" type="number" step="0.001"></div>
    <div class="campo"><label>Importe (entrada)</label><input id="lt-importe" type="number" step="0.01" placeholder="Se calcula si se deja vacio"></div>
    <div class="campo"><label>Documento</label><input id="lt-documento"></div>
    <div class="campo"><label>Contrapartida</label><select id="lt-contra">${opcionesCuentas('501')}</select></div>
    <div class="campo"><label>Almacen destino (transferencia)</label><select id="lt-destino">${(state.almacenes || []).map(a => `<option value="${esc(a.codigo)}">${esc(a.codigo)}</option>`).join('')}</select></div></div>
    <div class="acciones" style="justify-content:flex-end"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarLote()">Capturar y postear</button></div>`);
};
window.guardarLote = async () => {
  try {
    const producto = $('#lt-producto').value;
    const cantidad = Number($('#lt-cantidad').value);
    const tipo = $('#lt-tipo').value;
    const p = (state.productos || []).find(x => x.codigo === producto);
    if (tipo === 'TRANSFERENCIA') {
      const r = await api('POST', '/inventario/transferencias', { producto, destino: $('#lt-destino').value,
        cantidad, documento: $('#lt-documento').value, fecha: $('#lt-fecha').value });
      toast('Transferencia posteada (lote ' + r.lote + ')', 'ok');
    } else {
      const r = await api('POST', '/inventario/lotes', { tipo, fecha: $('#lt-fecha').value, movimientos: [{
        almacen: p.almacen, producto, documento: $('#lt-documento').value, cantidad,
        importe: $('#lt-importe').value ? Number($('#lt-importe').value) : null,
        contrapartida: $('#lt-contra').value }] });
      await api('POST', '/inventario/lotes/' + r.lote + '/postear');
      toast('Lote ' + r.lote + ' posteado', 'ok');
    }
    cerrarModal(); navegar('inventario');
  } catch (e) { toast(e.message, 'error'); }
};

window.verSubmayor = async (producto) => {
  try {
    const r = await api('GET', '/inventario/submayor/' + encodeURIComponent(producto));
    state.ultimoReporte = r.texto;
    abrirModal('Submayor de inventario', '<div class="reporte">' + esc(r.texto) + '</div>' +
      '<div class="acciones" style="justify-content:flex-end;margin-top:12px"><button class="btn sec" onclick="imprimirTexto()">Imprimir</button></div>');
  } catch (e) { toast(e.message, 'error'); }
};

/* ---------- Facturacion ---------- */
vistas.facturacion = async () => {
  const p = state.periodo;
  const [facturas, pedidos, clientes] = await Promise.all([
    api('GET', '/facturas?desde=' + p.ejercicio + '-01-01&hasta=' + p.ejercicio + '-12-31'),
    api('GET', '/pedidos'),
    api('GET', '/terceros?tipo=CLIENTE')
  ]);
  state.clientes = clientes;
  const filas = facturas.map(f => `<tr><td>${f.numero}</td><td>${esc(f.cliente)}</td><td>${esc(f.fecha)}</td>
    <td>${esc(f.vencimiento)}</td><td class="num">${fmt(f.subtotal)}</td><td class="num">${fmt(f.descuento)}</td>
    <td class="num">${fmt(f.total)}</td><td><span class="estado ${esc(f.estado)}">${esc(f.estado)}</span></td>
    <td class="acciones"><button class="btn sec pequeno" onclick="verFactura(${f.id})">Ver</button>
    ${f.estado === 'EMITIDA' ? `<button class="btn peligro pequeno" onclick="cancelarFactura(${f.id})">Cancelar</button>` : ''}</td></tr>`).join('');
  const filasPed = pedidos.map(p => `<tr><td>${p.numero}</td><td>${esc(p.cliente)}</td><td>${esc(p.fecha)}</td>
    <td class="num">${fmt(p.total)}</td><td><span class="estado ${esc(p.estado)}">${esc(p.estado)}</span></td>
    <td><button class="btn pequeno" onclick="facturarPedido(${p.id})">Facturar</button></td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Facturas emitidas</h2>
      <div class="acciones"><button class="btn" onclick="formFactura()">Emitir factura</button>
      <button class="btn sec" onclick="verReporte('facturas')">Relacion</button>
      <button class="btn sec" onclick="verReporte('facturas-canceladas')">Canceladas</button>
      <button class="btn sec" onclick="verReporte('plazos')">Plazos de cobro</button></div></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Numero</th><th>Cliente</th><th>Fecha</th><th>Vence</th>
        <th class="num">Subtotal</th><th class="num">Descuento</th><th class="num">Total</th><th>Estado</th><th></th></tr></thead>
        <tbody>${filas || '<tr><td colspan="9" class="vacio">Sin facturas</td></tr>'}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Pedidos pendientes</h2><button class="btn sec" onclick="formPedido()">Nuevo pedido</button></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Pedido</th><th>Cliente</th><th>Fecha</th><th class="num">Total</th><th>Estado</th><th></th></tr></thead>
      <tbody>${filasPed || '<tr><td colspan="6" class="vacio">Sin pedidos pendientes</td></tr>'}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Reportes de facturacion</h2></div>
      <div class="panel-cuerpo acciones">
        <button class="btn sec" onclick="verReporte('vencimientos')">Vencimientos</button>
        <button class="btn sec" onclick="verReporte('pedidos')">Pedidos pendientes</button>
        <button class="btn sec" onclick="verReporte('facturas')">Facturas del periodo</button>
      </div></div>`;
};

function filaLineaFactura(linea) {
  const productos = (state.productos || []).map(p => `<option value="${esc(p.codigo)}" ${p.codigo === (linea && linea.producto) ? 'selected' : ''}>${esc(p.codigo)}</option>`).join('');
  return `<tr>
    <td><select class="fl-producto"><option value="">(sin producto)</option>${productos}</select></td>
    <td><input class="fl-desc" placeholder="Descripcion" value="${linea ? esc(linea.descripcion) : ''}"></td>
    <td><input class="fl-cant" type="number" step="0.001" value="${linea ? linea.cantidad : 1}"></td>
    <td><input class="fl-precio" type="number" step="0.01" value="${linea ? linea.precio : 0}"></td>
    <td><button class="btn peligro pequeno" onclick="this.closest('tr').remove()">&times;</button></td></tr>`;
}

window.formFactura = () => {
  const clientes = (state.clientes || []).map(c => `<option value="${esc(c.codigo)}">${esc(c.codigo)} - ${esc(c.nombre)}</option>`).join('');
  abrirModal('Emitir factura', `<div class="campos">
    <div class="campo"><label>Cliente</label><select id="fa-cliente">${clientes}</select></div>
    <div class="campo"><label>Fecha</label><input id="fa-fecha" type="date" value="${hoy()}"></div>
    <div class="campo"><label>Vencimiento</label><input id="fa-vence" type="date" value="${hoy()}"></div>
    <div class="campo"><label>Descuento global (%)</label><input id="fa-descuento" type="number" step="0.01" value="0"></div></div>
    <div class="tabla-envoltura"><table><thead><tr><th>Producto</th><th>Descripcion</th><th>Cantidad</th><th>Precio</th><th></th></tr></thead>
      <tbody id="fa-lineas">${filaLineaFactura(null)}</tbody></table></div>
    <div class="acciones" style="margin-top:8px"><button class="btn sec pequeno" onclick="agregarLineaFactura()">+ Agregar linea</button></div>
    <div class="acciones" style="justify-content:flex-end;margin-top:12px"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarFactura()">Emitir factura</button></div>`);
};
window.agregarLineaFactura = () => { $('#fa-lineas').insertAdjacentHTML('beforeend', filaLineaFactura(null)); };

function leerLineas() {
  const lineas = [];
  document.querySelectorAll('#fa-lineas tr, #pe-lineas tr').forEach(tr => {
    const producto = tr.querySelector('select').value;
    const descripcion = tr.querySelector('.fl-desc').value;
    const cantidad = Number(tr.querySelector('.fl-cant').value || 0);
    const precio = Number(tr.querySelector('.fl-precio').value || 0);
    if (descripcion || producto) lineas.push({ producto: producto || null, descripcion, cantidad, precio, descuento: 0 });
  });
  return lineas;
}

window.guardarFactura = async () => {
  try {
    const f = await api('POST', '/facturas', { cliente: $('#fa-cliente').value, fecha: $('#fa-fecha').value,
      vencimiento: $('#fa-vence').value, descuento: Number($('#fa-descuento').value || 0), lineas: leerLineas() });
    cerrarModal(); toast('Factura ' + f.numero + ' emitida por ' + fmt(f.total), 'ok'); navegar('facturacion');
  } catch (e) { toast(e.message, 'error'); }
};

window.verFactura = async (id) => {
  try {
    const r = await api('GET', '/facturas/' + id);
    const f = r.factura;
    const filas = r.lineas.map(l => `<tr><td>${esc(l.producto || '')}</td><td>${esc(l.descripcion)}</td>
      <td class="num">${fmt(l.cantidad)}</td><td class="num">${fmt(l.precio)}</td><td class="num">${fmt(l.importe)}</td></tr>`).join('');
    abrirModal('Factura ' + f.numero, `<div class="campos">
      <div class="campo"><label>Cliente</label><div>${esc(f.cliente)}</div></div>
      <div class="campo"><label>Fecha</label><div>${esc(f.fecha)}</div></div>
      <div class="campo"><label>Vencimiento</label><div>${esc(f.vencimiento)}</div></div>
      <div class="campo"><label>Estado</label><div><span class="estado ${esc(f.estado)}">${esc(f.estado)}</span></div></div></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Producto</th><th>Descripcion</th><th class="num">Cantidad</th><th class="num">Precio</th><th class="num">Importe</th></tr></thead>
      <tbody>${filas}</tbody><tfoot><tr><th colspan="4">Subtotal</th><th class="num">${fmt(f.subtotal)}</th></tr>
      <tr><th colspan="4">Descuento</th><th class="num">${fmt(f.descuento)}</th></tr>
      <tr><th colspan="4">Total</th><th class="num">${fmt(f.total)}</th></tr></tfoot></table></div>
      ${f.motivoCancelacion ? '<div class="aviso">Cancelada: ' + esc(f.motivoCancelacion) + '</div>' : ''}`);
  } catch (e) { toast(e.message, 'error'); }
};

window.cancelarFactura = async (id) => {
  const motivo = prompt('Motivo de la cancelacion:');
  if (!motivo) return;
  try {
    await api('POST', '/facturas/' + id + '/cancelar', { motivo });
    toast('Factura cancelada. Emita una nueva si corresponde.', 'ok'); navegar('facturacion');
  } catch (e) { toast(e.message, 'error'); }
};

window.formPedido = () => {
  const clientes = (state.clientes || []).map(c => `<option value="${esc(c.codigo)}">${esc(c.codigo)} - ${esc(c.nombre)}</option>`).join('');
  abrirModal('Nuevo pedido', `<div class="campos">
    <div class="campo"><label>Cliente</label><select id="pe-cliente">${clientes}</select></div>
    <div class="campo"><label>Fecha</label><input id="pe-fecha" type="date" value="${hoy()}"></div></div>
    <div class="tabla-envoltura"><table><thead><tr><th>Producto</th><th>Descripcion</th><th>Cantidad</th><th>Precio</th><th></th></tr></thead>
      <tbody id="pe-lineas">${filaLineaFactura(null)}</tbody></table></div>
    <div class="acciones" style="margin-top:8px"><button class="btn sec pequeno" onclick="document.getElementById('pe-lineas').insertAdjacentHTML('beforeend', filaLineaFactura(null))">+ Agregar linea</button></div>
    <div class="acciones" style="justify-content:flex-end;margin-top:12px"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarPedido()">Crear pedido</button></div>`);
};
window.guardarPedido = async () => {
  try {
    await api('POST', '/pedidos', { cliente: $('#pe-cliente').value, fecha: $('#pe-fecha').value, lineas: leerLineas() });
    cerrarModal(); toast('Pedido creado', 'ok'); navegar('facturacion');
  } catch (e) { toast(e.message, 'error'); }
};
window.facturarPedido = async (id) => {
  const vence = prompt('Fecha de vencimiento (AAAA-MM-DD):', hoy());
  if (!vence) return;
  try {
    const f = await api('POST', '/pedidos/' + id + '/facturar', { fecha: hoy(), vencimiento: vence });
    toast('Pedido facturado con la factura ' + f.numero, 'ok'); navegar('facturacion');
  } catch (e) { toast(e.message, 'error'); }
};

/* ---------- Cobros y pagos ---------- */
vistas.cobros = async () => {
  const [documentos, edades, clientes, proveedores] = await Promise.all([
    api('GET', '/cobros/documentos'), api('GET', '/cobros/edades?tipo=CXC'),
    api('GET', '/terceros?tipo=CLIENTE'), api('GET', '/terceros?tipo=PROVEEDOR')
  ]);
  state.clientes = clientes; state.proveedores = proveedores;
  const filas = documentos.map(d => `<tr><td>${esc(d.tipo)}</td><td>${esc(d.tercero)}</td><td>${esc(d.documento)}</td>
    <td>${esc(d.fecha)}</td><td>${esc(d.vencimiento || '')}</td><td class="num">${fmt(d.importe)}</td>
    <td class="num">${fmt(d.pendiente)}</td><td>${esc(d.origen)}</td>
    <td>${d.tipo === 'CXC' && d.origen === 'OPERACION' ? `<button class="btn sec pequeno" onclick="transferirEfectos(${d.id})">A efectos</button>` : ''}</td></tr>`).join('');
  const filasEdad = edades.map(e => `<tr><td>${esc(e.tercero)}</td><td>${esc(e.nombre)}</td><td>${esc(e.documento)}</td>
    <td>${esc(e.vencimiento || '')}</td><td class="num">${fmt(e.pendiente)}</td><td class="num">${e.dias}</td><td>${esc(e.rango)}</td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Documentos por cobrar y pagar</h2>
      <div class="acciones"><button class="btn" onclick="formCobro('COBRO')">Registrar cobro</button>
      <button class="btn sec" onclick="formCobro('PAGO')">Registrar pago</button>
      <button class="btn sec" onclick="formDocumento()">Nuevo documento</button></div></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Tipo</th><th>Tercero</th><th>Documento</th><th>Fecha</th><th>Vence</th>
        <th class="num">Importe</th><th class="num">Pendiente</th><th>Origen</th><th></th></tr></thead>
        <tbody>${filas || '<tr><td colspan="9" class="vacio">Sin documentos</td></tr>'}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Analisis por edades de las cuentas por cobrar</h2>
      <div class="acciones"><button class="btn sec" onclick="verReporte('cobros-edades')">Ver reporte</button></div></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Tercero</th><th>Nombre</th><th>Documento</th><th>Vence</th>
        <th class="num">Pendiente</th><th class="num">Dias</th><th>Rango</th></tr></thead>
        <tbody>${filasEdad || '<tr><td colspan="7" class="vacio">Sin adeudos pendientes</td></tr>'}</tbody></table></div></div>`;
};

window.formDocumento = () => {
  abrirModal('Nuevo documento por cobrar o pagar', `<div class="campos">
    <div class="campo"><label>Tipo</label><select id="dc-tipo"><option value="CXC">Cuenta por cobrar</option><option value="CXP">Cuenta por pagar</option></select></div>
    <div class="campo"><label>Tercero</label><select id="dc-tercero">${(state.clientes || []).concat(state.proveedores || []).map(c => `<option value="${esc(c.codigo)}">${esc(c.codigo)} - ${esc(c.nombre)}</option>`).join('')}</select></div>
    <div class="campo"><label>Documento</label><input id="dc-documento"></div>
    <div class="campo"><label>Fecha</label><input id="dc-fecha" type="date" value="${hoy()}"></div>
    <div class="campo"><label>Vencimiento</label><input id="dc-vence" type="date" value="${hoy()}"></div>
    <div class="campo"><label>Importe</label><input id="dc-importe" type="number" step="0.01"></div>
    <div class="campo"><label>Cuenta de gasto (CxP)</label><select id="dc-gasto">${opcionesCuentas('503')}</select></div></div>
    <div class="acciones" style="justify-content:flex-end"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarDocumento()">Registrar</button></div>`);
};
window.guardarDocumento = async () => {
  try {
    await api('POST', '/cobros/documentos', { tipo: $('#dc-tipo').value, tercero: $('#dc-tercero').value,
      documento: $('#dc-documento').value, fecha: $('#dc-fecha').value, vencimiento: $('#dc-vence').value,
      importe: Number($('#dc-importe').value), moneda: 'CUP', cuentaGasto: $('#dc-gasto').value });
    cerrarModal(); toast('Documento registrado', 'ok'); navegar('cobros');
  } catch (e) { toast(e.message, 'error'); }
};

window.formCobro = (tipo) => {
  const terceros = tipo === 'COBRO' ? (state.clientes || []) : (state.proveedores || []);
  abrirModal(tipo === 'COBRO' ? 'Registrar cobro' : 'Registrar pago', `<div class="campos">
    <div class="campo"><label>Tercero</label><select id="cp-tercero">${terceros.map(c => `<option value="${esc(c.codigo)}">${esc(c.codigo)} - ${esc(c.nombre)}</option>`).join('')}</select></div>
    <div class="campo"><label>Documento</label><input id="cp-documento"></div>
    <div class="campo"><label>Fecha</label><input id="cp-fecha" type="date" value="${hoy()}"></div>
    <div class="campo"><label>Importe</label><input id="cp-importe" type="number" step="0.01"></div>
    <div class="campo"><label>Cuenta de caja o banco</label><select id="cp-caja">${opcionesCuentas('102')}</select></div></div>
    <div class="detalle">Si no indica aplicaciones, el sistema aplica el importe a los documentos pendientes mas antiguos (FIFO).</div>
    <div class="acciones" style="justify-content:flex-end;margin-top:12px"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarCobroPago('${tipo}')">Registrar</button></div>`);
};
window.guardarCobroPago = async (tipo) => {
  try {
    const ruta = tipo === 'COBRO' ? '/cobros/cobros' : '/cobros/pagos';
    await api('POST', ruta, { tercero: $('#cp-tercero').value, documento: $('#cp-documento').value,
      fecha: $('#cp-fecha').value, importe: Number($('#cp-importe').value), cuentaCaja: $('#cp-caja').value });
    cerrarModal(); toast(tipo + ' registrado', 'ok'); navegar('cobros');
  } catch (e) { toast(e.message, 'error'); }
};

window.transferirEfectos = async (id) => {
  if (!confirm('Transferir el documento a efectos por cobrar?')) return;
  try { await api('POST', '/cobros/efectos', { documentoId: id }); toast('Documento transferido a efectos', 'ok'); navegar('cobros'); }
  catch (e) { toast(e.message, 'error'); }
};

/* ---------- Activos fijos ---------- */
vistas.activos = async () => {
  const activos = await api('GET', '/activos');
  state.activos = activos;
  const filas = activos.map(a => `<tr><td>${esc(a.inventario)}</td><td>${esc(a.descripcion)}</td><td>${esc(a.area)}</td>
    <td class="num">${fmt(a.valorInicial)}</td><td class="num">${fmt(a.depreciacionAcum)}</td>
    <td class="num">${fmt(a.valorInicial - a.depreciacionAcum)}</td><td>${esc(a.estado)}</td>
    <td class="acciones"><button class="btn sec pequeno" onclick="verSubmayorActivo(${a.id})">Submayor</button>
    ${a.estado !== 'BAJA' ? `<button class="btn peligro pequeno" onclick="bajaActivo(${a.id})">Baja</button>` : ''}</td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Activos fijos tangibles</h2>
      <div class="acciones"><button class="btn" onclick="formActivo()">Cargar activo</button>
      <button class="btn sec" onclick="depreciarActivos()">Ejecutar depreciacion</button>
      <button class="btn sec" onclick="cerrarCargaActivos()">Cerrar carga inicial</button></div></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Inventario</th><th>Descripcion</th><th>Area</th>
        <th class="num">Valor</th><th class="num">Depreciacion</th><th class="num">Neto</th><th>Estado</th><th></th></tr></thead>
        <tbody>${filas || '<tr><td colspan="8" class="vacio">Sin activos fijos</td></tr>'}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Reportes de activos fijos</h2></div>
      <div class="panel-cuerpo acciones">
        <button class="btn sec" onclick="verReporte('activos-consecutivo')">Consecutivo</button>
        <button class="btn sec" onclick="verReporte('activos-totalmente')">Totalmente depreciados</button>
        <button class="btn sec" onclick="verReporte('activos-area')">Por area</button>
        <button class="btn sec" onclick="verReporte('activos-altas-bajas')">Altas y bajas</button>
        <button class="btn sec" onclick="verReporte('activos-saldos')">Saldos por cuenta</button>
      </div></div>`;
};

window.formActivo = () => {
  abrirModal('Cargar activo fijo', `<div class="campos">
    <div class="campo"><label>Numero de inventario</label><input id="af-inventario"></div>
    <div class="campo"><label>Descripcion</label><input id="af-descripcion"></div>
    <div class="campo"><label>Area de responsabilidad</label><input id="af-area"></div>
    <div class="campo"><label>Cuenta del activo</label><select id="af-cuenta">${opcionesCuentas('121')}</select></div>
    <div class="campo"><label>Cuenta de depreciacion</label><select id="af-depreciacion">${opcionesCuentas('122')}</select></div>
    <div class="campo"><label>Valor inicial</label><input id="af-valor" type="number" step="0.01"></div>
    <div class="campo"><label>Valor residual</label><input id="af-residual" type="number" step="0.01" value="0"></div>
    <div class="campo"><label>Vida util (meses)</label><input id="af-vida" type="number" value="60"></div>
    <div class="campo"><label>Fecha de alta</label><input id="af-fecha" type="date" value="${hoy()}"></div>
    <div class="campo"><label>Tipo</label><input id="af-tipo" value="GENERAL"></div></div>
    <div class="acciones" style="justify-content:flex-end"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarActivo()">Cargar activo</button></div>`);
};
window.guardarActivo = async () => {
  try {
    await api('POST', '/activos', { inventario: $('#af-inventario').value, descripcion: $('#af-descripcion').value,
      area: $('#af-area').value, cuenta: $('#af-cuenta').value, valorInicial: Number($('#af-valor').value),
      valorResidual: Number($('#af-residual').value), vidaMeses: Number($('#af-vida').value),
      fechaAlta: $('#af-fecha').value, tipo: $('#af-tipo').value, cuentaDepreciacion: $('#af-depreciacion').value });
    cerrarModal(); toast('Activo cargado', 'ok'); navegar('activos');
  } catch (e) { toast(e.message, 'error'); }
};
window.depreciarActivos = async () => {
  try {
    const c = await api('POST', '/activos/depreciar', { ejercicio: state.periodo.ejercicio, mes: state.periodo.mes });
    toast('Depreciacion ejecutada con el comprobante ' + c.numero, 'ok'); navegar('activos');
  } catch (e) { toast(e.message, 'error'); }
};
window.cerrarCargaActivos = async () => {
  try {
    await api('POST', '/activos/cerrar-carga', { ejercicio: state.periodo.ejercicio, mes: state.periodo.mes });
    toast('Carga inicial conciliada con el Mayor', 'ok');
  } catch (e) { toast(e.message, 'error'); }
};
window.bajaActivo = async (id) => {
  const motivo = prompt('Motivo de la baja:');
  if (!motivo) return;
  try { await api('POST', '/activos/' + id + '/baja', { fecha: hoy(), motivo }); toast('Activo dado de baja', 'ok'); navegar('activos'); }
  catch (e) { toast(e.message, 'error'); }
};
window.verSubmayorActivo = (id) => verReporte('activos-submayor', '&id=' + id);

/* ---------- Nominas ---------- */
vistas.nominas = async () => {
  const p = state.periodo;
  const [trabajadores, nominas] = await Promise.all([
    api('GET', '/trabajadores'), api('GET', '/nominas?ejercicio=' + p.ejercicio + '&mes=' + p.mes)
  ]);
  state.trabajadores = trabajadores;
  const filas = trabajadores.map(t => `<tr><td>${esc(t.codigo)}</td><td>${esc(t.nombre)}</td><td>${esc(t.categoria || '')}</td>
    <td class="num">${fmt(t.salarioBase)}</td><td class="num">${fmt(t.diasVacaciones)}</td><td class="num">${fmt(t.importeVacaciones)}</td></tr>`).join('');
  const filasNom = nominas.map(n => `<tr><td>${n.id}</td><td>${esc(n.tipo)}</td><td>${esc(n.fecha)}</td>
    <td class="num">${fmt(n.total)}</td><td><span class="estado ${esc(n.estado)}">${esc(n.estado)}</span></td>
    <td class="acciones"><button class="btn sec pequeno" onclick="verNomina(${n.id})">Ver</button>
    <button class="btn sec pequeno" onclick="verReporte('nomina','&id=${n.id}')">Reporte</button></td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Trabajadores</h2><button class="btn" onclick="formTrabajador()">Nuevo trabajador</button></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Codigo</th><th>Nombre</th><th>Categoria</th><th class="num">Salario base</th>
        <th class="num">Dias vacaciones</th><th class="num">Importe vacaciones</th></tr></thead>
        <tbody>${filas || '<tr><td colspan="6" class="vacio">Sin trabajadores</td></tr>'}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Nominas del periodo</h2>
      <div class="acciones"><button class="btn" onclick="formNomina()">Calcular nomina</button>
      <button class="btn sec" onclick="verReporte('vacaciones')">Submayor de vacaciones</button>
      <button class="btn sec" onclick="verReporte('alerta-vacaciones')">Alerta 20 dias</button></div></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Id</th><th>Tipo</th><th>Fecha</th><th class="num">Total bruto</th><th>Estado</th><th></th></tr></thead>
      <tbody>${filasNom || '<tr><td colspan="6" class="vacio">Sin nominas en el periodo</td></tr>'}</tbody></table></div></div>`;
};

window.formTrabajador = () => {
  abrirModal('Nuevo trabajador', `<div class="campos">
    <div class="campo"><label>Codigo</label><input id="tr-codigo"></div>
    <div class="campo"><label>Nombre</label><input id="tr-nombre"></div>
    <div class="campo"><label>Salario base</label><input id="tr-salario" type="number" step="0.01"></div>
    <div class="campo"><label>Categoria</label><input id="tr-categoria"></div></div>
    <div class="acciones" style="justify-content:flex-end"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarTrabajador()">Crear</button></div>`);
};
window.guardarTrabajador = async () => {
  try {
    await api('POST', '/trabajadores', { codigo: $('#tr-codigo').value, nombre: $('#tr-nombre').value,
      salarioBase: Number($('#tr-salario').value), categoria: $('#tr-categoria').value });
    cerrarModal(); toast('Trabajador creado', 'ok'); navegar('nominas');
  } catch (e) { toast(e.message, 'error'); }
};

window.formNomina = () => {
  const filas = (state.trabajadores || []).map(t => `<tr><td>${esc(t.codigo)} - ${esc(t.nombre)}</td>
    <td><input class="no-dias" type="number" step="0.01" value="30"></td>
    <td><input class="no-otros" type="number" step="0.01" value="0"></td>
    <td class="num">${fmt(t.salarioBase)}</td></tr>`).join('');
  abrirModal('Calcular nomina', `<div class="campos">
    <div class="campo"><label>Tipo</label><select id="no-tipo"><option>SUELDO</option><option>JORNAL</option><option>VACACIONES</option></select></div>
    <div class="campo"><label>Fecha</label><input id="no-fecha" type="date" value="${hoy()}"></div></div>
    <div class="tabla-envoltura"><table><thead><tr><th>Trabajador</th><th>Dias</th><th>Otros descuentos</th><th class="num">Salario base</th></tr></thead>
      <tbody>${filas}</tbody></table></div>
    <div class="detalle" style="margin-top:8px">Se aplican los por cientos configurados: 9.09% vacaciones, seguridad social e impuesto por utilizacion de la fuerza de trabajo.</div>
    <div class="acciones" style="justify-content:flex-end;margin-top:12px"><button class="btn sec" onclick="cerrarModal()">Cancelar</button>
    <button class="btn" onclick="guardarNomina()">Calcular y contabilizar</button></div>`);
};
window.guardarNomina = async () => {
  try {
    const entradas = [];
    document.querySelectorAll('#modal-cuerpo tbody tr').forEach(tr => {
      const trabajador = tr.querySelector('td').textContent.split(' - ')[0];
      entradas.push({ trabajador, dias: Number(tr.querySelector('.no-dias').value),
        otrosDescuentos: Number(tr.querySelector('.no-otros').value) });
    });
    const n = await api('POST', '/nominas', { tipo: $('#no-tipo').value, fecha: $('#no-fecha').value, entradas });
    cerrarModal(); toast('Nomina ' + n.id + ' calculada por ' + fmt(n.total) + ' CUP', 'ok'); navegar('nominas');
  } catch (e) { toast(e.message, 'error'); }
};
window.verNomina = async (id) => {
  try {
    const r = await api('GET', '/nominas/' + id);
    const filas = r.detalles.map(d => `<tr><td>${esc(d.trabajador)}</td><td>${esc(d.nombre)}</td>
      <td class="num">${fmt(d.dias)}</td><td class="num">${fmt(d.salario)}</td><td class="num">${fmt(d.vacaciones)}</td>
      <td class="num">${fmt(d.seguridadSocial)}</td><td class="num">${fmt(d.impuestoFt)}</td>
      <td class="num">${fmt(d.otros)}</td><td class="num">${fmt(d.neto)}</td></tr>`).join('');
    abrirModal('Nomina ' + id, `<div class="tabla-envoltura"><table><thead><tr><th>Codigo</th><th>Trabajador</th><th class="num">Dias</th>
      <th class="num">Salario</th><th class="num">Vacaciones</th><th class="num">Seg. social</th><th class="num">Imp. F.T.</th>
      <th class="num">Otros</th><th class="num">Neto</th></tr></thead><tbody>${filas}</tbody></table></div>`);
  } catch (e) { toast(e.message, 'error'); }
};

/* ---------- Reportes ---------- */
const TIPOS_REPORTE = [
  ['balance', 'Balance general'], ['resultados', 'Estado de resultados'],
  ['comprobacion', 'Balance de comprobacion'], ['comprobantes', 'Edicion de comprobantes'],
  ['listado', 'Listado de comprobantes'], ['mayor', 'Consulta al Mayor'],
  ['historico', 'Fichero historico'], ['inventario-productos', 'Inventario: productos'],
  ['inventario-saldos', 'Inventario: saldos'], ['inventario-submayor', 'Inventario: submayor'],
  ['inventario-ociosos', 'Inventario: ociosos'], ['inventario-lento', 'Inventario: lento movimiento'],
  ['inventario-conteo', 'Inventario: conteo'], ['cobros-edades', 'Cobros: analisis por edades'],
  ['cobros-submayor', 'Cobros: submayor'], ['cobros-operaciones', 'Cobros: registro de operaciones'],
  ['facturas', 'Facturas del periodo'], ['facturas-canceladas', 'Facturas canceladas'],
  ['plazos', 'Plazos de cobro'], ['vencimientos', 'Vencimientos'], ['pedidos', 'Pedidos pendientes'],
  ['activos-consecutivo', 'Activos: consecutivo'], ['activos-totalmente', 'Activos: totalmente depreciados'],
  ['activos-area', 'Activos: por area'], ['activos-submayor', 'Activos: submayor'],
  ['activos-altas-bajas', 'Activos: altas y bajas'], ['activos-traslados', 'Activos: traslados'],
  ['activos-revalorizaciones', 'Activos: revalorizaciones'], ['activos-reparaciones', 'Activos: reparaciones'],
  ['activos-saldos', 'Activos: saldos'], ['nomina', 'Nomina'], ['vacaciones', 'Submayor de vacaciones'],
  ['alerta-vacaciones', 'Alerta de vacaciones'], ['flujo-caja', 'Flujo de caja'],
  ['conciliacion', 'Conciliacion bancaria'], ['auditoria', 'Traza de auditoria']
];

vistas.reportes = async () => {
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Reportes</h2></div>
      <div class="panel-cuerpo">
        <div class="campos">
          <div class="campo"><label>Reporte</label><select id="rp-tipo">${TIPOS_REPORTE.map(t => `<option value="${t[0]}">${t[1]}</option>`).join('')}</select></div>
          <div class="campo"><label>Cuenta</label><select id="rp-cuenta">${opcionesCuentas('101')}</select></div>
          <div class="campo"><label>Producto</label><input id="rp-producto" placeholder="Codigo de producto"></div>
          <div class="campo"><label>Tercero</label><input id="rp-tercero" placeholder="Codigo de tercero"></div>
          <div class="campo"><label>Id (submayor / nomina / conciliacion)</label><input id="rp-id" type="number"></div>
          <div class="campo"><label>Desde</label><input id="rp-desde" type="date" value="${state.periodo.ejercicio}-01-01"></div>
          <div class="campo"><label>Hasta</label><input id="rp-hasta" type="date" value="${hoy()}"></div>
          <div class="campo"><label>Pagina desde</label><input id="rp-pagina-desde" type="number" value="1" min="1"></div>
          <div class="campo"><label>Pagina hasta</label><input id="rp-pagina-hasta" type="number" placeholder="Ultima"></div>
        </div>
        <div class="acciones"><button class="btn" onclick="reporteDesdeFormulario()">Ver reporte</button>
        <button class="btn sec" onclick="guardarReporteDesdeFormulario()">Guardar en archivo</button></div>
      </div></div>
    <div id="rp-resultado"></div>`;
};

function extraReporte() {
  const extra = [];
  const cuenta = $('#rp-cuenta') ? $('#rp-cuenta').value : '';
  const producto = $('#rp-producto') ? $('#rp-producto').value : '';
  const tercero = $('#rp-tercero') ? $('#rp-tercero').value : '';
  const id = $('#rp-id') ? $('#rp-id').value : '';
  const desde = $('#rp-desde') ? $('#rp-desde').value : '';
  const hasta = $('#rp-hasta') ? $('#rp-hasta').value : '';
  if (cuenta) extra.push('cuenta=' + encodeURIComponent(cuenta));
  if (producto) extra.push('producto=' + encodeURIComponent(producto));
  if (tercero) extra.push('tercero=' + encodeURIComponent(tercero));
  if (id) extra.push('id=' + encodeURIComponent(id));
  if (desde) extra.push('desde=' + encodeURIComponent(desde));
  if (hasta) extra.push('hasta=' + encodeURIComponent(hasta));
  return extra.length ? '&' + extra.join('&') : '';
}

window.reporteDesdeFormulario = () => verReporte($('#rp-tipo').value);
window.guardarReporteDesdeFormulario = () => guardarReporte($('#rp-tipo').value);

window.verReporte = async (tipo, extra) => {
  try {
    let consulta = extra || '';
    if (consulta === '') consulta = extraReporte();
    if (tipo === 'mayor' && consulta.indexOf('cuenta=') < 0) {
      const cuenta = prompt('Cuenta contable:', '101'); if (!cuenta) return;
      consulta = '&cuenta=' + encodeURIComponent(cuenta);
    }
    if (tipo === 'inventario-submayor' && consulta.indexOf('producto=') < 0) {
      const producto = prompt('Codigo de producto:'); if (!producto) return;
      consulta = '&producto=' + encodeURIComponent(producto);
    }
    if (tipo === 'cobros-submayor' && consulta.indexOf('tercero=') < 0) {
      const tercero = prompt('Codigo de tercero:'); if (!tercero) return;
      consulta = '&tercero=' + encodeURIComponent(tercero);
    }
    if ((tipo === 'activos-submayor' || tipo === 'nomina' || tipo === 'conciliacion' || tipo === 'inventario-diferencias') && consulta.indexOf('id=') < 0) {
      const id = prompt('Identificador:'); if (!id) return;
      consulta = '&id=' + encodeURIComponent(id);
    }
    const p = state.periodo;
    let url = '/reportes/' + tipo + '?ejercicio=' + p.ejercicio + '&mes=' + p.mes + consulta;
    const desde = $('#rp-pagina-desde') ? $('#rp-pagina-desde').value : '';
    const hasta = $('#rp-pagina-hasta') ? $('#rp-pagina-hasta').value : '';
    if (desde) url += '&paginaDesde=' + desde;
    if (hasta) url += '&paginaHasta=' + hasta;
    const r = await api('GET', url);
    state.ultimoReporte = r.texto;
    state.reporteActual = { tipo, consulta };
    const contenido = '<div class="reporte">' + esc(r.texto) + '</div>' +
      '<div class="acciones" style="justify-content:space-between;margin-top:12px">' +
      '<span class="detalle">' + r.paginas + ' pagina(s)</span><span class="acciones">' +
      '<button class="btn sec" onclick="reimprimirReporte()">Reimprimir rango</button>' +
      '<button class="btn sec" onclick="guardarReporteActual()">Guardar</button>' +
      '<button class="btn" onclick="imprimirTexto()">Imprimir</button></span></div>';
    if ($('#rp-resultado')) $('#rp-resultado').innerHTML = '<div class="panel"><div class="panel-cab"><h2>Vista previa</h2></div><div class="panel-cuerpo">' + contenido + '</div></div>';
    else abrirModal('Reporte', contenido);
  } catch (e) { toast(e.message, 'error'); }
};

window.reimprimirReporte = async () => {
  const desde = prompt('Pagina desde:', '1'); if (!desde) return;
  const hasta = prompt('Pagina hasta:', ''); if (!hasta) return;
  const r = state.reporteActual;
  const p = state.periodo;
  try {
    const datos = await api('GET', '/reportes/' + r.tipo + '?ejercicio=' + p.ejercicio + '&mes=' + p.mes +
      r.consulta + '&paginaDesde=' + desde + '&paginaHasta=' + hasta);
    state.ultimoReporte = datos.texto;
    abrirModal('Reimpresion', '<div class="reporte">' + esc(datos.texto) + '</div>' +
      '<div class="acciones" style="justify-content:flex-end;margin-top:12px"><button class="btn" onclick="imprimirTexto()">Imprimir</button></div>');
  } catch (e) { toast(e.message, 'error'); }
};

window.guardarReporte = async (tipo, extra) => {
  try {
    const p = state.periodo;
    const consulta = extra || extraReporte();
    const r = await api('GET', '/reportes/' + tipo + '?ejercicio=' + p.ejercicio + '&mes=' + p.mes + consulta + '&guardar=true');
    toast('Reporte guardado en ' + r.archivo, 'ok');
  } catch (e) { toast(e.message, 'error'); }
};
window.guardarReporteActual = () => {
  const r = state.reporteActual;
  if (r) guardarReporte(r.tipo, r.consulta);
};

window.imprimirTexto = () => {
  const ventana = window.open('', '_blank');
  ventana.document.write('<html><head><title>Reporte Ekonova</title></head><body><pre style="font-family:Consolas,monospace;font-size:12px">' +
    esc(state.ultimoReporte || '') + '</pre></body></html>');
  ventana.document.close();
  ventana.print();
};

/* ---------- Auditoria y salvas ---------- */
vistas.auditoria = async () => {
  const [auditoria, salvas] = await Promise.all([api('GET', '/auditoria?limite=200'), api('GET', '/salvas')]);
  const filas = auditoria.map(a => `<tr><td>${esc(a.fecha.replace('T', ' ').slice(0, 19))}</td><td>${esc(a.usuario)}</td>
    <td>${esc(a.proceso)}</td><td>${esc(a.entidad || '')}</td><td>${esc(a.detalle)}</td></tr>`).join('');
  const filasSalva = salvas.map(s => `<tr><td>${esc(s.fecha.replace('T', ' ').slice(0, 19))}</td><td>${esc(s.usuario)}</td>
    <td>${esc(s.tipo)}</td><td>${esc(s.ruta)}</td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Salvas de informacion</h2>
      <div class="acciones"><button class="btn" onclick="crearSalva()">Crear salva</button>
      <button class="btn sec" onclick="exportarDatos()">Exportar CSV</button>
      <button class="btn sec" onclick="verReporte('auditoria')">Reporte de trazas</button></div></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Fecha</th><th>Usuario</th><th>Tipo</th><th>Ruta</th></tr></thead>
      <tbody>${filasSalva || '<tr><td colspan="4" class="vacio">Sin salvas registradas</td></tr>'}</tbody></table></div></div>
    <div class="panel"><div class="panel-cab"><h2>Traza de auditoria (ultimos 200 procesos)</h2></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Fecha</th><th>Usuario</th><th>Proceso</th><th>Entidad</th><th>Detalle</th></tr></thead>
      <tbody>${filas || '<tr><td colspan="5" class="vacio">Sin registros</td></tr>'}</tbody></table></div></div>`;
};

window.crearSalva = async () => {
  try {
    const r = await api('POST', '/salvas', { tipo: 'MANUAL' });
    toast('Salva creada en ' + r.ruta, 'ok'); navegar('auditoria');
  } catch (e) { toast(e.message, 'error'); }
};
window.exportarDatos = async () => {
  try {
    const r = await api('POST', '/datos/exportar', {});
    toast('Exportados ' + r.archivos.length + ' archivos CSV', 'ok');
  } catch (e) { toast(e.message, 'error'); }
};

/* ---------- Ayuda ---------- */
const AYUDAS = [
  ['contabilidad.comprobante', 'Comprobante de operaciones', 'Capture las partidas indicando cuenta, descripcion, debito y credito. El comprobante debe cuadrar antes de postearse. El numero de documento primario es obligatorio.'],
  ['contabilidad.posteo', 'Posteo al Mayor', 'El posteo asigna numeracion consecutiva y traslada el comprobante al Mayor. Solo se permite en el periodo vigente.'],
  ['contabilidad.cierre', 'Cierres', 'El cierre mensual exige comprobantes posteados, modulos cerrados y salva previa. El cierre anual exige ademas cuentas nominales cerradas y estados financieros emitidos.'],
  ['contabilidad.apertura', 'Apertura de saldos', 'Registre los saldos del Balance de Comprobacion. El cierre de la apertura exige que el balance este cuadrado.'],
  ['caja.conciliacion', 'Conciliacion bancaria', 'Seleccione los movimientos conciliados y registre el saldo del estado de cuenta. El sistema compara el saldo del banco con el de libros.'],
  ['inventario.movimiento', 'Movimientos de inventario', 'El importe se calcula con el costo promedio. Solo se postean los movimientos sin diferencias.'],
  ['cobros.operacion', 'Cobros y pagos', 'Aplique cobros o pagos totales o parciales. Sin aplicaciones, el sistema aplica FIFO por vencimiento.'],
  ['facturacion.emitir', 'Facturacion', 'La factura se numera automaticamente y no puede modificarse: debe cancelarla y emitir otra.'],
  ['activos.depreciacion', 'Activos fijos', 'Depreciacion lineal mensual: (valor inicial - residual) / vida util en meses.'],
  ['nomina.calculo', 'Nominas', 'Se aplican 9.09% de vacaciones, seguridad social e impuesto por utilizacion de la fuerza de trabajo.'],
  ['reportes', 'Reportes', 'Todos los reportes incluyen entidad, titulo, periodo, fecha de impresion y paginacion; se pueden reimprimir por rango de paginas.']
];

vistas.ayuda = async () => {
  const filas = AYUDAS.map(a => `<tr><td>${esc(a[1])}</td><td>${esc(a[2])}</td></tr>`).join('');
  $('#contenido').innerHTML = `
    <div class="panel"><div class="panel-cab"><h2>Ayuda en linea</h2></div>
      <div class="tabla-envoltura"><table><thead><tr><th>Proceso</th><th>Explicacion</th></tr></thead><tbody>${filas}</tbody></table></div>
      <div class="panel-cuerpo"><div class="aviso">Documentacion completa: manual de usuario y de explotacion en la carpeta <b>docs/</b> del sistema.</div></div></div>`;
};

/* ---------- Arranque ---------- */
if (state.token) iniciar(); else $('#login').classList.remove('hidden');
