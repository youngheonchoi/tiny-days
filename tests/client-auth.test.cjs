const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const {createHash} = require('node:crypto');
const {createClientAuth} = require('../electron/client-auth.cjs');
const safeStorage = {isAsyncEncryptionAvailable:async()=>true, encryptStringAsync:async s=>Buffer.from('encrypted:'+s), decryptStringAsync:async b=>({result:b.toString().slice(10),shouldReEncrypt:false})};
const token = 'a'.repeat(43);
const attemptId = '11111111-1111-4111-8111-111111111111';
const result = (value,status=200)=>new Response(status===204?null:JSON.stringify(value),{status});
test('native login keeps proof/token out of renderer results and restores encrypted sessions',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-auth-'));
 const opened=[];let challenge,profile={authenticated:true,nickname:'농장주',farmName:null},revoked=false;
 const request=async(url,options)=>{
  const route=new URL(url).pathname,body=options.body?JSON.parse(options.body):null;
  if(route.endsWith('/login-attempts')){challenge=body.challenge;return result({attemptId});}
  if(route.endsWith('/exchange')){assert.equal(createHash('sha256').update(body.verifier).digest('hex'),challenge);return result({pending:false,token});}
  assert.equal(options.headers.Authorization,'Bearer '+token);
  if(revoked)return result({},401);
  if(route.endsWith('/farm')){profile={...profile,farmName:body.name};return result(profile);}
  if(route.endsWith('/logout'))return result(null,204);
  return result(profile);
 };
 try{
  const auth=await createClientAuth({directory,safeStorage,request,openExternal:async url=>opened.push(url)});
  assert.deepEqual(await auth.handle('state'),{authenticated:false});
  assert.deepEqual(await auth.handle('login'),{pending:true});
  assert.match(opened[0],/^http:\/\/localhost:8080\/auth\/desktop\/start\?attempt=/);
  assert.ok(!opened[0].includes(challenge));
  const poll=await auth.handle('poll');assert.equal(poll.profile.authenticated,true);assert.ok(!JSON.stringify(poll).includes(token));
  await auth.handle('farm-name',{name:'쿼카 농장'});
  const restored=await createClientAuth({directory,safeStorage,request,openExternal:async()=>{}});
  assert.equal((await restored.handle('state')).farmName,'쿼카 농장');
  revoked=true;assert.deepEqual(await restored.handle('state'),{authenticated:false});
  assert.equal(fs.existsSync(path.join(directory,'client-session.enc')),false);
 }finally{fs.rmSync(directory,{recursive:true,force:true});}
});
test('cancelled login cannot install a token from a late response',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-cancel-'));let release;
 try{
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url)=>new URL(url).pathname.endsWith('/exchange')?new Promise(resolve=>{release=()=>resolve(result({pending:false,token}));}):result({attemptId})});
  await auth.handle('login');const poll=auth.handle('poll');await auth.handle('cancel');release();
  assert.deepEqual(await poll,{pending:false});assert.deepEqual(await auth.handle('state'),{authenticated:false});
 }finally{fs.rmSync(directory,{recursive:true,force:true});}
});
test('native client rejects remote HTTP and invalid API URL paths',async()=>{
 const args={directory:os.tmpdir(),safeStorage,openExternal:async()=>{}};
 await assert.rejects(createClientAuth({...args,baseURL:'http://example.com/api/client'}));
 await assert.rejects(createClientAuth({...args,baseURL:'https://example.com/arbitrary'}));
});
