import assert from 'node:assert/strict';
import { pathToFileURL } from 'node:url';
import { webcrypto } from 'node:crypto';
if (!globalThis.crypto) globalThis.crypto = webcrypto;
const {default: worker} = await import(pathToFileURL(process.argv[2]));
const ctx = {waitUntil(){}};
async function send(env, body) {
  const request = new Request('https://worker.example/chat', {method:'POST', headers:{'X-API-Key':'test-key','Content-Type':'application/json'}, body:JSON.stringify(body)});
  const response = await worker.fetch(request, env, ctx);
  return {status:response.status, body:await response.json()};
}
let count=0;
const env={APP_API_KEY:'test-key', AI:{async run(model, input) {
  count++;
  if (count===1) {
    assert(input.tools.some(t=>t.function?.name==='workspace_write'));
    return {tool_calls:[{id:'local-1',name:'workspace_write',arguments:{path:'hello.txt',content:'hello'}},{id:'server-1',name:'run_code',arguments:{code:'2+2'}}]};
  }
  assert(input.messages.some(m=>m.role==='tool' && m.tool_call_id==='local-1'));
  return {response:'done'};
}}};
let first=await send(env,{message:'write',workspace_protocol:1});
assert.equal(first.status,200); assert.equal(first.body.workspace_pending.length,1); assert.equal(first.body.workspace_pending[0].name,'workspace_write');
assert(first.body.workspace_trace.some(m=>m.role==='tool' && m.tool_call_id==='server-1'));
const trace=[...first.body.workspace_trace,{role:'tool',tool_call_id:'local-1',content:'{"ok":true}'}];
let second=await send(env,{message:'write',workspace_protocol:1,workspace_trace:trace});
assert.equal(second.status,200); assert.equal(second.body.answer,'done');
let old=await send({APP_API_KEY:'test-key',AI:{async run(model,input){assert(!input.tools.some(t=>t.function?.name==='workspace_write'));return {response:'legacy'};}}},{message:'hello'});
assert.equal(old.status,200); assert.equal(old.body.answer,'legacy');
console.log('worker protocol mock tests: passed');
