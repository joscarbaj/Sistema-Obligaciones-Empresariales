'use strict';
// Copiar a scripts/api-jd.js del proyecto Electron EXISTENTE.
const http = require('node:http');
const crypto = require('node:crypto');
const { iniciarSesion, obtenerUsuariosActivos } = require('../src/services/authService');
const { obtenerEmpresas } = require('../src/services/empresaService');
const obl = require('../src/services/obligacionService');
const dash = require('../src/services/dashboardService');
const db = require('../src/main/database');
const HOST = process.env.JD_API_HOST || '127.0.0.1';
const PORT = Number(process.env.JD_API_PORT || 3000);
const TTL = 8 * 60 * 60 * 1000;
const sessions = new Map();
const attempts = new Map();
function error(status, message) { return Object.assign(new Error(message), { status }); }
function send(res, status, payload) {
    res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' });
    res.end(JSON.stringify(payload));
}
function ok(res, data, status = 200) { send(res, status, { ok: true, datos: data }); }
function id(value) {
    const n = Number(value);
    if (!Number.isSafeInteger(n) || n < 1) throw error(400, 'Identificador inválido.');
    return n;
}
async function body(req) {
    if (!/^application\/json(?:\s*;|$)/i.test(req.headers['content-type'] || '')) throw error(415, 'Se requiere application/json.');
    let size = 0; const chunks = [];
    for await (const chunk of req) {
        size += chunk.length;
        if (size > 32768) throw error(413, 'Solicitud demasiado grande.');
        chunks.push(chunk);
    }
    try {
        const data = JSON.parse(Buffer.concat(chunks).toString('utf8'));
        if (!data || typeof data !== 'object' || Array.isArray(data)) throw Error();
        return data;
    } catch (_) { throw error(400, 'JSON inválido.'); }
}
function validateDate(value, required = false) {
    if (!value && !required) return '';
    if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) throw error(400, 'Fecha inválida. Use AAAA-MM-DD.');
    const d = new Date(value + 'T00:00:00Z');
    if (!Number.isFinite(d.getTime()) || d.toISOString().slice(0, 10) !== value) throw error(400, 'Fecha inválida.');
    return value;
}
function obligation(data) {
    const codigo = typeof data.codigo === 'string' ? data.codigo.trim() : '';
    const titulo = typeof data.titulo === 'string' ? data.titulo.trim() : '';
    if (!/^[0-9]{1,40}$/.test(codigo)) throw error(400, 'El código solo acepta números (máximo 40).');
    if (!/^[A-Za-zÁÉÍÓÚáéíóúÑñÜü ]{1,200}$/.test(titulo)) throw error(400, 'El título solo acepta letras y espacios.');
    const fecha_inicio = validateDate(data.fecha_inicio);
    const fecha_vencimiento = validateDate(data.fecha_vencimiento, true);
    if (fecha_inicio && fecha_inicio > fecha_vencimiento) throw error(400, 'El vencimiento no puede ser anterior al inicio.');
    if (data.dias_alerta === '' || data.dias_alerta == null) throw error(400, 'Ingrese los días de anticipación.');
    const dias_alerta = Number(data.dias_alerta);
    if (!Number.isInteger(dias_alerta) || dias_alerta < 0 || dias_alerta > 36500) throw error(400, 'Días de anticipación inválidos.');
    const monto = data.monto_referencia == null || data.monto_referencia === '' ? null : String(data.monto_referencia);
    if (monto !== null && !/^\d{1,12}(\.\d{1,2})?$/.test(monto)) throw error(400, 'Monto inválido (máximo dos decimales).');
    const prioridad = data.prioridad || 'MEDIA';
    if (!['BAJA','MEDIA','ALTA','CRITICA'].includes(prioridad)) throw error(400, 'Prioridad inválida.');
    const descripcion = typeof data.descripcion === 'string' ? data.descripcion.trim() : '';
    if (descripcion.length > 1000) throw error(400, 'Descripción demasiado larga.');
    return { id_empresa: id(data.id_empresa), id_tipo_obligacion: id(data.id_tipo_obligacion), codigo, titulo, descripcion, fecha_inicio, fecha_vencimiento, dias_alerta, monto_referencia: monto, prioridad, responsable_usuario: data.responsable_usuario ? id(data.responsable_usuario) : null, requiere_renovacion: data.requiere_renovacion === true };
}
function clean() {
    const now = Date.now();
    for (const [token,s] of sessions) if (s.expires <= now) sessions.delete(token);
    for (const [key,s] of attempts) if (s.expires <= now) attempts.delete(key);
}
async function activeSession(req) {
    const token = /^Bearer ([a-f0-9]{64})$/.exec(req.headers.authorization || '')?.[1];
    const s = token && sessions.get(token);
    if (!s || s.expires <= Date.now()) throw error(401, 'Sesión expirada. Inicie sesión nuevamente.');
    const pool = await db.getPool();
    const result = await pool.request().input('id', db.sql.Int, s.user.id_usuario).query('SELECT id_usuario FROM seg.Usuario WHERE id_usuario = @id AND activo = 1 AND bloqueado = 0');
    if (!result.recordset.length) { sessions.delete(token); throw error(401, 'Usuario no disponible.'); }
    return { ...s, token };
}
const server = http.createServer(async (req,res) => {
    try {
        clean();
        const url = new URL(req.url, 'http://localhost');
        const p = url.pathname; const method = req.method;
        if (method === 'GET' && p === '/api/health') { await db.probarConexion(); return ok(res, { estado: 'conectado' }); }
        if (method === 'POST' && p === '/api/auth/login') {
            const data = await body(req);
            const ip = req.socket.remoteAddress || 'local';
            const count = attempts.get(ip) || { n: 0, expires: Date.now() + 60000 };
            if (count.n >= 10) throw error(429, 'Demasiados intentos. Intente nuevamente en un minuto.');
            count.n++; attempts.set(ip, count);
            if (typeof data.usuario !== 'string' || !data.usuario.trim() || data.usuario.length > 80 || typeof data.password !== 'string' || !data.password || data.password.length > 256) throw error(400, 'Ingrese usuario y contraseña válidos.');
            const r = await iniciarSesion(data.usuario.trim(), data.password);
            if (!r.ok) throw error(401, 'Usuario o contraseña incorrectos.');
            if (sessions.size >= 500) throw error(503, 'Demasiadas sesiones activas.');
            const token = crypto.randomBytes(32).toString('hex');
            sessions.set(token, { user: r.usuario, expires: Date.now() + TTL });
            return ok(res, { token, usuario: r.usuario });
        }
        const s = await activeSession(req);
        if (method === 'POST' && p === '/api/auth/logout') { sessions.delete(s.token); return ok(res, {}); }
        if (method === 'GET' && p === '/api/dashboard') {
            const resumen = await dash.obtenerResumen();
            const proximas = await dash.obtenerProximas();
            return ok(res, { resumen, proximas });
        }
        if (method === 'GET' && p === '/api/empresas') return ok(res, await obtenerEmpresas(false));
        if (method === 'GET' && p === '/api/catalogos') return ok(res, { empresas: await obtenerEmpresas(false), tipos: await obl.obtenerTipos(), usuarios: await obtenerUsuariosActivos() });
        if (p === '/api/obligaciones' && method === 'GET') return ok(res, await obl.obtenerObligaciones());
        if (p === '/api/obligaciones' && method === 'POST') return ok(res, await obl.crearObligacion(obligation(await body(req)), s.user.id_usuario), 201);
        const match = /^\/api\/obligaciones\/(\d+)(\/estado)?$/.exec(p);
        if (match) {
            const key = id(match[1]);
            const current = await obl.obtenerObligacionPorId(key);
            if (!current) throw error(404, 'No se encontró la obligación.');
            if (!match[2] && method === 'GET') return ok(res, current);
            if (!match[2] && method === 'PUT') return ok(res, await obl.actualizarObligacion(key, obligation(await body(req))));
            if (match[2] && method === 'PATCH') {
                const data = await body(req);
                if (!['ATENDIDA','CERRADA','CANCELADA'].includes(data.estado)) throw error(400, 'Estado no permitido.');
                return ok(res, await obl.cambiarEstado(key, data.estado));
            }
        }
        throw error(404, 'Ruta no encontrada.');
    } catch (e) {
        const known = e.status || (/Ya existe una obligación/.test(e.message) ? 409 : 0);
        if (!known) console.error(e);
        if (!res.headersSent && !res.destroyed) send(res, known || 500, { ok: false, mensaje: known ? e.message : 'Error del servidor. Revise la terminal de la API.' });
    }
});
server.requestTimeout = 30000;
server.headersTimeout = 10000;
server.on('error', e => { console.error('No se pudo iniciar la API:', e.message); process.exitCode = 1; });
server.listen(PORT, HOST, () => console.log(`API JD: http://${HOST}:${PORT}/api/health\nMantenga esta terminal abierta. Solo desarrollo local.`));
for (const signal of ['SIGINT','SIGTERM']) process.on(signal, () => server.close(async () => { await db.cerrarConexion(); process.exit(0); }));
