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
  if(route.endsWith('/floor'))return result({name:'바닥선',imageDataUrl:'data:image/png;base64,dGVzdA=='});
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
  assert.deepEqual(await restored.handle('floor'),{name:'바닥선',imageDataUrl:'data:image/png;base64,dGVzdA=='});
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

test('farm food routes validate reservation IDs, animal IDs and normalized drop positions',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-food-auth-'));
 const calls=[];
 try {
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url,options)=>{
   calls.push({route:new URL(url).pathname,body:options.body?JSON.parse(options.body):undefined});return result({drops:[],returned:0,care:null});
  }});
  await auth.handle('food-drops');
  await auth.handle('drop-food',{id:attemptId,itemId:attemptId,position:'0.25',startY:'0.4'});
  await auth.handle('eat-food-drop',{id:attemptId,animalId:attemptId});
  assert.equal(calls[0].route,'/api/client/farm/animals/food-drops');
  assert.deepEqual(calls[1].body,{id:attemptId,itemId:attemptId,position:0.25,startY:0.4});
  assert.equal(calls[2].route,'/api/client/farm/animals/food-drops/'+attemptId+'/eat');
  for(const payload of [{id:'../me',itemId:attemptId,position:'0.5',startY:'0.5'},{id:attemptId,itemId:attemptId,position:'',startY:'0.5'},{id:attemptId,itemId:attemptId,position:'0.5',startY:'2'},{id:attemptId,itemId:attemptId,position:'NaN',startY:'0.5'}]) await assert.rejects(auth.handle('drop-food',payload));
  await assert.rejects(auth.handle('eat-food-drop',{id:attemptId,animalId:'../me'}));
  assert.equal(calls.length,3);
 } finally { fs.rmSync(directory,{recursive:true,force:true}); }
});

test('care bridge validates animal actions, names, and purchase requests',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-care-auth-'));
 const calls=[];
 try {
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url,options)=>{
   calls.push({route:new URL(url).pathname,method:options.method,body:options.body?JSON.parse(options.body):undefined});return result([]);
  }});
  await auth.handle('care-shop');
  await auth.handle('buy-care-item',{itemId:attemptId,requestId:attemptId});
  await auth.handle('animal-care',{id:attemptId,action:'feed',itemId:attemptId});
  await auth.handle('animal-care',{id:attemptId,action:'toy',itemId:''});
  await auth.handle('name-animal',{id:attemptId,name:' 토리 '});
  assert.equal(calls[0].route,'/api/client/farm/animals/shop');
  assert.deepEqual(calls[1].body,{itemId:attemptId,requestId:attemptId});
  assert.equal(calls[2].route,'/api/client/farm/animals/'+attemptId+'/feed');
  assert.deepEqual(calls[3].body,{itemId:null});
  assert.deepEqual(calls[4],{route:'/api/client/farm/animals/'+attemptId+'/name',method:'POST',body:{name:'토리'}});
  for(const payload of [{id:'../me',action:'feed'},{id:attemptId,action:'delete'},{id:attemptId,action:'pet',itemId:'../x'}]) await assert.rejects(auth.handle('animal-care',payload));
  await assert.rejects(auth.handle('buy-care-item',{itemId:attemptId,requestId:'bad'}));
  await assert.rejects(auth.handle('name-animal',{id:'../me',name:'토리'}));
  await assert.rejects(auth.handle('name-animal',{id:attemptId,name:' '}));
  await assert.rejects(auth.handle('name-animal',{id:attemptId,name:'가'.repeat(11)}));
  assert.equal(calls.length,5);
 } finally { fs.rmSync(directory,{recursive:true,force:true}); }
});

test('decoration routes validate identifiers, positions and versions before sending mutations',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-decoration-auth-'));
 const item='22222222-2222-4222-8222-222222222222';
 const calls=[];
 try {
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url,options)=>{
   calls.push({route:new URL(url).pathname,method:options.method,body:options.body?JSON.parse(options.body):undefined});
   return result({placements:[],items:[]});
  }});
  await auth.handle('decorations');
  await auth.handle('decoration-image',{id:item});
  await auth.handle('place-decoration',{id:attemptId,itemId:item,position:'0.25'});
  await auth.handle('move-decoration',{id:attemptId,position:'0.75',version:'0'});
  await auth.handle('remove-decoration',{id:attemptId,version:'1'});
  await auth.handle('inventory-image',{id:item});
  await auth.handle('shelter-animals');
  await auth.handle('shelter-animal-image',{id:item});
  await auth.handle('owned-animals');
  await auth.handle('owned-animal-image',{id:item});
  await auth.handle('adopt-animal',{id:item});
  await auth.handle('animal-collection');
  await auth.handle('collection-animal-image',{id:item});
  assert.equal(calls[0].route,'/api/client/farm/decorations');
  assert.equal(calls[1].route,'/api/client/farm/decorations/items/'+item+'/image');
  assert.deepEqual(calls[2].body,{id:attemptId,itemId:item,position:0.25});
  assert.deepEqual(calls[3].body,{position:0.75,version:0});
  assert.deepEqual(calls[4].body,{version:1});
  assert.equal(calls[5].route,'/api/client/farm/inventory/'+item+'/image');
  assert.equal(calls[6].route,'/api/client/shelter/animals');
  assert.equal(calls[7].route,'/api/client/shelter/animals/'+item+'/image');
  assert.equal(calls[8].route,'/api/client/farm/animals');
  assert.equal(calls[9].route,'/api/client/farm/animals/'+item+'/image');
  assert.equal(calls[10].route,'/api/client/shelter/animals/'+item+'/adopt');
  assert.equal(calls[10].method,'POST');
  assert.deepEqual(calls[10].body,{});
  assert.equal(calls[11].route,'/api/client/collection/animals');
  assert.equal(calls[12].route,'/api/client/collection/animals/'+item+'/image');
  for(const payload of [{id:'../floor',itemId:item,position:'0.5'},{id:attemptId,itemId:item,position:''},{id:attemptId,itemId:item,position:'NaN'},{id:attemptId,itemId:item,position:'2'}])
   await assert.rejects(auth.handle('place-decoration',payload));
  await assert.rejects(auth.handle('remove-decoration',{id:attemptId,version:'-1'}));
  await assert.rejects(auth.handle('inventory-image',{id:'../floor'}));
  await assert.rejects(auth.handle('shelter-animal-image',{id:'../animals'}));
  await assert.rejects(auth.handle('owned-animal-image',{id:'../animals'}));
  await assert.rejects(auth.handle('adopt-animal',{id:'../animals'}));
  await assert.rejects(auth.handle('collection-animal-image',{id:'../animals'}));
  assert.equal(calls.length,13);
 } finally { fs.rmSync(directory,{recursive:true,force:true}); }
});
