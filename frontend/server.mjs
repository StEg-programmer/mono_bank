import http from 'node:http';
import https from 'node:https';
import {readFile} from 'node:fs/promises';
import {fileURLToPath} from 'node:url';
import path from 'node:path';

// No dependencies, credentials, internal routes, or directory listing.
const root = path.resolve(fileURLToPath(new URL('./public/', import.meta.url)));
const gateway = new URL(process.env.GATEWAY_URL || 'http://127.0.0.1:8080');
if (!['http:', 'https:'].includes(gateway.protocol)) throw new Error('Invalid GATEWAY_URL');
const types = {'.html':'text/html; charset=utf-8', '.css':'text/css; charset=utf-8', '.js':'text/javascript; charset=utf-8'};
const allowed = new Set(['authorization', 'content-type', 'accept', 'idempotency-key']);
export const proxyHeaders = headers => Object.fromEntries(Object.entries(headers).filter(([key]) => allowed.has(key.toLowerCase())));
export function publicApiPath(url) {
  return /^\/api\/(auth|customers|accounts|transfers|transactions|cards|currencies|credits|limits|documents|notifications|audit)(\/|\?|$)/.test(url) && !/%2f|%5c|%2e|\\|\.\./i.test(url.split('?')[0]);
}
export function createServer() {
  return http.createServer(async (req, res) => {
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('Referrer-Policy', 'no-referrer');
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('Content-Security-Policy', "default-src 'self'; script-src 'self'; style-src 'self'; connect-src 'self'; img-src 'self' blob:; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
    const pathname = (req.url || '/').split('?')[0];
    if (pathname.startsWith('/api/')) {
      if (!publicApiPath(req.url)) {res.writeHead(404).end();return;}
      if (req.headers.origin && req.headers.origin !== `http://${req.headers.host}`) {
        res.writeHead(403).end(); return;
      }
      const headers = proxyHeaders(req.headers);
      const transport = gateway.protocol === 'https:' ? https : http;
      const upstream = transport.request(new URL(req.url, gateway), {method:req.method, headers}, reply => {
        res.writeHead(reply.statusCode, Object.fromEntries(Object.entries(reply.headers).filter(([key]) => ['content-type','content-disposition'].includes(key))));
        reply.pipe(res);
      });
      upstream.setTimeout(35000, () => upstream.destroy(new Error('Gateway timeout')));
      upstream.on('error', () => {
        if (!res.headersSent) res.writeHead(502, {'Content-Type':'application/json; charset=utf-8'}).end(JSON.stringify({code:'GATEWAY_UNAVAILABLE', message:'Gateway недоступен. Результат отправленной денежной операции может быть неизвестен.'}));
        else res.destroy();
      });
      req.on('aborted', () => upstream.destroy());
      req.pipe(upstream);
      return;
    }
    if (!['GET', 'HEAD'].includes(req.method)) { res.writeHead(405).end(); return; }
    try {
      const decoded = decodeURIComponent(pathname);
      const file = path.resolve(root, '.' + (decoded === '/' ? '/index.html' : decoded));
      if (!file.startsWith(root + path.sep) || !types[path.extname(file)]) {res.writeHead(404).end(); return;}
      const data = await readFile(file);
      res.writeHead(200, {'Content-Type':types[path.extname(file)]});
      res.end(req.method === 'HEAD' ? undefined : data);
    } catch {res.writeHead(404).end();}
  });
}
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const port = Number(process.env.PORT || 3000);
  createServer().listen(port, process.env.HOST || '127.0.0.1', () => console.log(`MiniBank: http://localhost:${port} (Gateway: ${gateway.origin})`));
}
