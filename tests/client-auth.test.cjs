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

test('coupon bridge sends only the code under the native session and refreshes the profile after success', async () => {
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-coupon-'));
 try {
  fs.writeFileSync(path.join(directory,'client-session.enc'),await safeStorage.encryptStringAsync(token));
  let balance='0',attempts=0;const profiles=[];
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},onProfile:p=>profiles.push(p),request:async(url,options)=>{
   assert.equal(options.headers.Authorization,'Bearer '+token);
   const route=new URL(url).pathname;
   if(route.endsWith('/me'))return result({authenticated:true,points:balance});
   assert.equal(route,'/api/client/me/coupons');assert.equal(options.method,'POST');
   assert.deepEqual(JSON.parse(options.body),{code:'winter2026'});attempts++;
   if(attempts>1)return result({message:'이미 사용한 쿠폰이에요.'},409);
   balance='1000';return result({code:'WINTER2026',points:'1000',items:[]});
  }});
  const receipt=await auth.handle('redeem-coupon',{code:' winter2026 ',points:'999999',memberId:attemptId});
  assert.equal(receipt.points,'1000');assert.equal(profiles.at(-1).points,'1000');
  await assert.rejects(auth.handle('redeem-coupon',{code:'winter2026'}),e=>e.status===409);
  assert.equal((await auth.handle('state')).authenticated,true);
  for(const code of ['', 'bad!', 'a'.repeat(41), '../me', 42])await assert.rejects(auth.handle('redeem-coupon',{code}));
  assert.equal(attempts,2);
 } finally {fs.rmSync(directory,{recursive:true,force:true});}
});

test('walk bridge validates animal place and idempotency IDs and keeps reward selection on the server', async () => {
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-walk-auth-'));
 const calls=[];
 try {
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url,options)=>{
   calls.push({route:new URL(url).pathname,method:options.method,body:options.body?JSON.parse(options.body):undefined});return result({});
  }});
  await auth.handle('walk-state');
  await auth.handle('care-equipment');
  const payload={id:attemptId,placeId:attemptId,requestId:attemptId};
  await auth.handle('walk-start',{...payload,rewardItemId:attemptId});
  assert.equal(calls[0].route,'/api/client/farm/walks');
  assert.equal(calls[0].method,'GET');
  assert.equal(calls[1].route,'/api/client/farm/animals/equipment');
  assert.deepEqual(calls[2],{route:'/api/client/farm/walks',method:'POST',body:payload});
  for (const key of ['id','placeId','requestId']) await assert.rejects(auth.handle('walk-start',{...payload,[key]:'../other'}));
  assert.equal(calls.length,3);
  const returning={id:attemptId,endsAt:'2026-12-11T12:00:00Z'};
  await auth.handle('walk-return',{...returning,rewardItemId:attemptId});
  assert.deepEqual(calls[3],{route:'/api/client/farm/walks/return',method:'POST',body:returning});
  for(const invalid of [{...returning,id:'../other'},{...returning,endsAt:'bad'},{id:attemptId}])
   await assert.rejects(auth.handle('walk-return',invalid));
  assert.equal(calls.length,4);
  await auth.handle('walk-thumbnail',{id:attemptId});
  assert.equal(calls[4].route,'/api/client/farm/walks/places/'+attemptId+'/thumbnail');
  await assert.rejects(auth.handle('walk-thumbnail',{id:'../other'}));
  assert.equal(calls.length,5);
 } finally {fs.rmSync(directory,{recursive:true,force:true});}
});

test('signup holds native proof privately, submits explicit declarations and saves only a successful session', async () => {
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-signup-'));
 const policies={termsVersion:'v1',privacyVersion:'v1',registrationEnabled:true};
 let registered=false, proof;
 const opened=[];
 try {
  const auth=await createClientAuth({directory,safeStorage,openExternal:async url=>opened.push(url),request:async(url,options)=>{
   const route=new URL(url).pathname,body=options.body?JSON.parse(options.body):null;
   if(route.endsWith('/login-attempts'))return result({attemptId});
   if(route.endsWith('/exchange')){proof=body.verifier;return result({pending:false,signupRequired:true,policies});}
   if(route.endsWith('/register')){
    assert.equal(body.verifier,proof); assert.equal(body.termsVersion,'v1'); assert.equal(body.privacyVersion,'v1');
    if(!body.termsAccepted || !body.ageConfirmed)return result({message:'확인 필요'},400);
    registered=true;return result({pending:false,token});
   }
   if(route.endsWith('/me'))return result({authenticated:registered});
   throw new Error('unexpected request '+route);
  }});
  await auth.handle('login');
  const signup=await auth.handle('poll');
  assert.deepEqual(signup,{pending:false,signupRequired:true,policies});assert.ok(!JSON.stringify(signup).includes(proof));
  assert.equal(fs.existsSync(path.join(directory,'client-session.enc')),false);
  await assert.rejects(auth.handle('signup',{termsVersion:'v1',privacyVersion:'v1',termsAccepted:'true',ageConfirmed:'false'}));
  assert.equal(fs.existsSync(path.join(directory,'client-session.enc')),false);
  const complete=await auth.handle('signup',{termsVersion:'v1',privacyVersion:'v1',termsAccepted:'true',ageConfirmed:'true'});
  assert.equal(complete.profile.authenticated,true);assert.ok(!JSON.stringify(complete).includes(token));
  assert.equal(fs.existsSync(path.join(directory,'client-session.enc')),true);
  await auth.handle('open-policy',{page:'privacy'});await auth.handle('open-policy',{page:'contact'});
  assert.equal(opened[1],'http://localhost:8080/privacy');assert.equal(opened[2],'mailto:tiny.days.service@gmail.com');
  await assert.rejects(auth.handle('open-policy',{page:'https://evil.example/'}));assert.equal(opened.length,3);
 } finally {fs.rmSync(directory,{recursive:true,force:true});}
});

test('cancel prevents a late signup response from installing credentials',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-signup-cancel-'));let release,cancelled=false;
 try {
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url)=>{
   const route=new URL(url).pathname;
   if(route.endsWith('/register'))return new Promise(resolve=>{release=()=>resolve(result({pending:false,token}));});
   if(route.endsWith('/cancel')){cancelled=true;return result(null,204);}
   return result({attemptId});
  }});
  await auth.handle('login');const signup=auth.handle('signup',{});await auth.handle('cancel');release();
  assert.deepEqual(await signup,{pending:false});assert.equal(cancelled,true);assert.deepEqual(await auth.handle('state'),{authenticated:false});
  await assert.rejects(auth.handle('signup',{}),error=>error.status===410);
  assert.equal(fs.existsSync(path.join(directory,'client-session.enc')),false);
 } finally {fs.rmSync(directory,{recursive:true,force:true});}
});

test('basket bridge posts visits, pickup and opening and validates identifiers',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-baskets-'));
 try {
  const calls=[];
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url,options)=>{calls.push({path:new URL(url).pathname,method:options.method});return result({collected:true});}});
  await auth.handle('basket-visit');await auth.handle('basket-collect',{id:attemptId});await auth.handle('basket-open',{id:attemptId});
  assert.deepEqual(calls,[{path:'/api/client/farm/baskets/visit',method:'POST'},{path:'/api/client/farm/baskets/'+attemptId+'/collect',method:'POST'},{path:'/api/client/farm/baskets/'+attemptId+'/open',method:'POST'}]);
  await assert.rejects(auth.handle('basket-collect',{id:'../me'}));await assert.rejects(auth.handle('basket-open',{id:'../me'})); assert.equal(calls.length,3);
 } finally { fs.rmSync(directory,{recursive:true,force:true}); }
});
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

test('login exchange stops sending requests after completion, cancellation, failure or expiry', async () => {
 for (const ending of ['complete', 'cancel', 401, 410, 503]) {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'tiny-days-login-end-'));
  let exchanges = 0, ready = false;
  try {
   const auth = await createClientAuth({directory, safeStorage, openExternal: async () => {},
    request: async url => {
     const route = new URL(url).pathname;
     if (route.endsWith('/login-attempts')) return result({attemptId});
     if (route.endsWith('/exchange')) {
      exchanges++;
      if (!ready) return result({pending: true});
      return typeof ending === 'number' ? result({message: '로그인 종료'}, ending) : result({pending: false, token});
     }
     if (route.endsWith('/me')) return result({authenticated: true});
     throw new Error('Unexpected request: ' + route);
    }});
   assert.deepEqual(await auth.handle('poll'), {pending: false});
   assert.equal(exchanges, 0);
   await auth.handle('login');
   assert.deepEqual(await auth.handle('poll'), {pending: true});
   ready = true;
   if (ending === 'cancel') await auth.handle('cancel');
   else if (typeof ending === 'number') await assert.rejects(auth.handle('poll'), error => error.status === ending);
   else assert.equal((await auth.handle('poll')).profile.authenticated, true);
   const finishedCount = exchanges;
   for (let i = 0; i < 3; i++) assert.deepEqual(await auth.handle('poll'), {pending: false});
   assert.equal(exchanges, finishedCount);
   assert.equal(auth.getProfile().authenticated, ending === 'complete');
   assert.equal(fs.existsSync(path.join(directory, 'client-session.enc')), ending === 'complete');
  } finally {
   fs.rmSync(directory, {recursive: true, force: true});
  }
 }
});

test('ordinary authenticated requests detect revoked sessions without polling and retain login on server errors', async () => {
 const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'tiny-days-session-actions-'));
 const profiles = [], routes = [];
 let status = 200;
 try {
  fs.writeFileSync(path.join(directory, 'client-session.enc'), await safeStorage.encryptStringAsync(token));
  const auth = await createClientAuth({directory, safeStorage, openExternal: async () => {},
   onProfile: value => profiles.push(value),
   request: async (url, options) => {
    const route = new URL(url).pathname;
    routes.push(route);
    assert.equal(options.headers.Authorization, 'Bearer ' + token);
    if (route.endsWith('/me')) return result({authenticated: true, farmName: '테스트 농장'});
    return result(status === 200 ? [] : {message: '인증 또는 서버 오류'}, status);
   }});
  await auth.handle('state');
  status = 503;
  await assert.rejects(auth.handle('owned-animals'), error => error.status === 503);
  assert.equal(profiles.at(-1).authenticated, true);
  assert.equal(fs.existsSync(path.join(directory, 'client-session.enc')), true);
  status = 401;
  await assert.rejects(auth.handle('owned-animals'), error => error.status === 401);
  assert.deepEqual(profiles.at(-1), {authenticated: false});
  assert.equal(fs.existsSync(path.join(directory, 'client-session.enc')), false);
  assert.deepEqual(routes, ['/api/client/me', '/api/client/farm/animals', '/api/client/farm/animals']);
 } finally {
  fs.rmSync(directory, {recursive: true, force: true});
 }
});
test('native client rejects remote HTTP and invalid API URL paths',async()=>{
 const args={directory:os.tmpdir(),safeStorage,openExternal:async()=>{}};
 await assert.rejects(createClientAuth({...args,baseURL:'http://example.com/api/client'}));
 await assert.rejects(createClientAuth({...args,baseURL:'https://example.com/arbitrary'}));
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
  await auth.handle('animal-care',{id:attemptId,action:'feed'});
  await auth.handle('animal-care',{id:attemptId,action:'toy',itemId:''});
  await auth.handle('name-animal',{id:attemptId,name:' 토리 '});
  assert.equal(calls[0].route,'/api/client/farm/animals/shop');
  assert.deepEqual(calls[1].body,{itemId:attemptId,requestId:attemptId});
  assert.equal(calls[2].route,'/api/client/farm/animals/'+attemptId+'/feed');
  assert.deepEqual(calls[2].body,{itemId:null});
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

test('account overview bridge uses the authenticated self endpoint',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-overview-'));
 try {
  const calls=[];
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url)=>{calls.push(new URL(url).pathname);return result({sections:[]});}});
  assert.deepEqual(await auth.handle('account-overview'),{sections:[]});
  assert.deepEqual(calls,['/api/client/me/overview']);
 } finally {fs.rmSync(directory,{recursive:true,force:true});}
});

test('withdrawal validates confirmation, keeps login after failure, and erases local credentials after success',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-withdraw-'));
 fs.writeFileSync(path.join(directory,'client-session.enc'),Buffer.from('encrypted:'+token));
 let fail=true, calls=0;
 try {
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url,options)=>{
   if(new URL(url).pathname.endsWith('/me/withdraw')){calls++;assert.equal(options.headers.Authorization,'Bearer '+token);assert.deepEqual(JSON.parse(options.body),{confirmation:'회원탈퇴'});return fail?result({message:'실패'},500):result(null,204);}
   return result({authenticated:true});
  }});
  await auth.handle('state');
  await assert.rejects(auth.handle('withdraw-account',{confirmation:'삭제'}));assert.equal(calls,0);
  await assert.rejects(auth.handle('withdraw-account',{confirmation:'회원탈퇴'}));
  assert.equal(fs.existsSync(path.join(directory,'client-session.enc')),true);assert.equal(auth.getProfile().authenticated,true);
  fail=false;await auth.handle('withdraw-account',{confirmation:'회원탈퇴'});
  assert.equal(fs.existsSync(path.join(directory,'client-session.enc')),false);assert.deepEqual(auth.getProfile(),{authenticated:false});
  assert.deepEqual(await auth.handle('state'),{authenticated:false});
 } finally {fs.rmSync(directory,{recursive:true,force:true});}
});

test('board list and detail use public native routes and validate inputs',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-board-'));
 const calls=[];
 try {
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url,options)=>{calls.push(new URL(url).pathname+new URL(url).search);assert.equal(options.headers.Authorization,undefined);return result({items:[]});}});
  await auth.handle('board-posts',{page:'0'});await auth.handle('board-post',{id:attemptId});
  assert.deepEqual(calls,['/api/client/posts?page=0','/api/client/posts/'+attemptId]);
  await assert.rejects(auth.handle('board-posts',{page:'../me'}));await assert.rejects(auth.handle('board-post',{id:'../me'}));assert.equal(calls.length,2);
 }finally{fs.rmSync(directory,{recursive:true,force:true});}
});

test('shelter intake adoption bridge validates IDs and fetches personal daily state',async()=>{
 const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-intake-adopt-'));const calls=[];
 try{
  const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url)=>{calls.push(new URL(url).pathname);return result({entries:[],canAdopt:false});}});
  await auth.handle('shelter-intake-state');await auth.handle('adopt-shelter-intake',{id:attemptId});
  assert.deepEqual(calls,['/api/client/shelter/intakes/state','/api/client/shelter/intakes/'+attemptId+'/adopt']);
  await assert.rejects(auth.handle('adopt-shelter-intake',{id:'../me'}));assert.equal(calls.length,2);
 }finally{fs.rmSync(directory,{recursive:true,force:true});}
});
