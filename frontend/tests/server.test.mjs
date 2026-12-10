import {test, before, after} from 'node:test';
import assert from 'node:assert/strict';
import {createServer,proxyHeaders,publicApiPath} from '../server.mjs';

let server,origin;
before(async()=>{
  server=createServer();await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
  origin=`http://127.0.0.1:${server.address().port}`;
});
after(()=>new Promise(resolve=>server.close(resolve)));
test('HTML and every production module are served with correct MIME and security headers',async()=>{
  for(const [url,type] of [['/','text/html'],['/styles.css','text/css'],...['api','app','banking','credits','employee','operations','ui','messages'].map(n=>[`/js/${n}.js`,'text/javascript'])]) {
    const response=await fetch(origin+url);
    assert.equal(response.status,200,url);
    assert.ok(response.headers.get('content-type').startsWith(type));
    assert.equal(response.headers.get('cache-control'),'no-store');
    assert.ok(response.headers.get('content-security-policy').includes("connect-src 'self'"));
    assert.ok((await response.text()).length>0);
  }
});
test('static server does not expose secrets, source server, or internal routes',async()=>{
  for(const url of ['/.env','/server.mjs','/package.json','/internal/accounts/operations','/api/internal/notifications','/api/auth/%2e%2e/internal','/js/%2e%2e/%2e%2e/.env']) {
    assert.equal((await fetch(origin+url)).status,404,url);
  }
});
test('proxy only allows public Gateway paths and strips identity and cookie headers',()=>{
  assert.equal(publicApiPath('/api/accounts/123/deposit?x=1'),true);
  for(const path of ['/internal/accounts','/api/foo','/api/auth/../internal','/api/auth/%2f..%2finternal','/api/auth/%2e%2e/internal']) assert.equal(publicApiPath(path),false);
  assert.deepEqual(proxyHeaders({'authorization':'Bearer token','idempotency-key':'key','content-type':'application/json','X-User-Id':'spoof','x-customer-id':'spoof','x-role':'EMPLOYEE',cookie:'secret',host:'other'}),{'authorization':'Bearer token','idempotency-key':'key','content-type':'application/json'});
});
test('cross-origin API request is rejected before forwarding',async()=>{
  assert.equal((await fetch(origin+'/api/accounts',{method:'POST',headers:{Origin:'https://foreign.example'}})).status,403);
});
