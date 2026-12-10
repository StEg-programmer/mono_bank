import {test,beforeEach} from 'node:test';
import assert from 'node:assert/strict';
// Isolated transport unit tests; these are not a replacement for real service/browser QA.
const storage=()=>{const values=new Map();return {getItem:key=>values.get(key)??null,setItem:(key,value)=>values.set(key,value),removeItem:key=>values.delete(key),clear:()=>values.clear()};};
globalThis.localStorage=storage();globalThis.sessionStorage=storage();
globalThis.window=new EventTarget();
Object.defineProperty(globalThis.navigator,'locks',{configurable:true,value:{request:async(_name,_options,fn)=>fn({})}});
const {auth,encode,Decimal}=await import('../public/js/api.js');
const {money,mine}=await import('../public/js/operations.js');
const user={userId:'test-only-user',role:'CUSTOMER',token:'unit-test-token'};
const input={label:'Тест перевода',url:'/api/transfers',body:{amount:new Decimal('10.10'),sourceAccountId:'source',targetAccountId:'target'}};
beforeEach(()=>{localStorage.clear();sessionStorage.clear();auth.set(user);});
test('decimal amounts are encoded without floating point conversion',()=>{
  assert.equal(encode({amount:new Decimal('99999999999999999.99')}),'{"amount":99999999999999999.99}');
  assert.equal(encode({amount:new Decimal('001.20')}),'{"amount":1.20}');
  assert.throws(()=>new Decimal('1e5'));
});
test('timeout has no automatic retry; manual replay preserves exact body and key after reload',async()=>{
  const sent=[];
  globalThis.fetch=async(url,options)=>{sent.push({url,...options});throw new TypeError('network');};
  await assert.rejects(money(input));
  assert.equal(sent.length,1);assert.equal(mine()[0].state,'unknown');
  await assert.rejects(money(input),/Сначала повторите/);
  const previous=JSON.parse(localStorage.getItem('minibank.operations.v1'))[0];
  globalThis.fetch=async(url,options)=>{sent.push({url,...options});return Response.json({id:'transaction-1',amount:10.10,operationId:options.headers['Idempotency-Key'],currency:'MDL'});};
  await money({},previous);
  assert.equal(sent[0].body,sent[1].body);assert.equal(sent[0].headers['Idempotency-Key'],sent[1].headers['Idempotency-Key']);
  assert.equal(mine().length,1);assert.equal(mine()[0].state,'confirmed');
});
test('double click is blocked while the first request is pending',async()=>{
  let finish,key;globalThis.fetch=(_url,options)=>{key=options.headers['Idempotency-Key'];return new Promise(resolve=>finish=resolve);};
  const first=money(input);await assert.rejects(money(input),/Дождитесь/);
  finish(Response.json({id:'transaction-1',operationId:key,amount:10.1,currency:'MDL'}));await first;
  assert.equal(mine().length,1);
});
test('5xx and in-progress conflicts remain unknown; business refusal is definitive',async()=>{
  for(const [status,code,state] of [[503,'SERVICE_UNAVAILABLE','unknown'],[409,'OPERATION_IN_PROGRESS','unknown'],[409,'ALREADY_PROCESSING','unknown'],[422,'INSUFFICIENT_FUNDS','rejected']]){
    localStorage.clear();globalThis.fetch=async()=>Response.json({code},{status});
    await assert.rejects(money(input));assert.equal(mine()[0].state,state,code);
  }
});
test('PROCESSING or incomplete ACK is never presented as success',async()=>{
  for(const result of [{id:'payment-1',status:'PROCESSING'},{}]){
    localStorage.clear();globalThis.fetch=async()=>Response.json(result);
    await assert.rejects(money(input));assert.equal(mine()[0].state,'unknown');
  }
});
test('401 clears JWT but preserves the original request for the same user',async()=>{
  globalThis.fetch=async()=>Response.json({code:'UNAUTHORIZED'},{status:401});
  await assert.rejects(money(input));assert.equal(auth.get(),null);
  auth.set(user);assert.equal(mine()[0].state,'unknown');
  const old=mine()[0];auth.set({...user,userId:'another-user'});
  assert.equal(mine().length,0);await assert.rejects(money({},old),/другому пользователю/);
});
test('credit approval replay keeps the original application URL without a fabricated idempotency header',async()=>{
  const requests=[];globalThis.fetch=async(url,options)=>{requests.push({url,...options});throw new Error('network');};
  await assert.rejects(money({label:'Одобрение',url:'/api/credits/applications/app-1/approve',keyRequired:false}));
  const saved=mine()[0];globalThis.fetch=async(url,options)=>{requests.push({url,...options});return Response.json({id:'loan-1',status:'ACTIVE',disbursementTransactionId:'transaction-1'});};
  await money({},saved);assert.equal(requests[0].url,requests[1].url);assert.equal(requests[1].headers['Idempotency-Key'],undefined);
});
test('storage failure prevents sending money',async()=>{
  let count=0;globalThis.fetch=async()=>{count++;return Response.json({id:'tx'});};
  const original=localStorage.setItem;localStorage.setItem=()=>{throw new Error('disk full');};
  try {await assert.rejects(money(input));assert.equal(count,0);} finally {localStorage.setItem=original;}
});
test('card payment needs a completed status and transaction ACK, while REJECTED is not success',async()=>{
  const payment={label:'Оплата',url:'/api/cards/card-1/payments',body:{amount:new Decimal('10.10'),merchant:'Unit test'}};
  for(const [result,state] of [[{id:'pay-1',status:'COMPLETED'},'unknown'],[{id:'pay-1',status:'REJECTED'},'rejected'],[{id:'pay-1',status:'COMPLETED',transactionId:'tx-1'},'confirmed']]){
    localStorage.clear();globalThis.fetch=async()=>Response.json(result);
    try {await money(payment);} catch(error) {assert.equal(state,'unknown');}
    assert.equal(mine()[0].state,state);
  }
});
