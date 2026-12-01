const fs = require('node:fs');
const path = require('node:path');
const { randomBytes, createHash } = require('node:crypto');

async function createClientAuth({directory, safeStorage, openExternal, onProfile, baseURL = process.env.TINY_DAYS_API_BASE_URL || 'http://localhost:8080/api/client', request = fetch}) {
  const base = new URL(baseURL.replace(/\/$/, '') + '/');
  if (base.protocol !== 'https:' && !(base.protocol === 'http:' && ['localhost','127.0.0.1','[::1]'].includes(base.hostname))) throw new Error('API must use HTTPS or localhost');
  if (!base.pathname.endsWith('/api/client/') || base.username || base.password || base.search || base.hash) throw new Error('Invalid client API URL');
  const file = path.join(directory, 'client-session.enc');
  let token = null, pending = null, profile = { authenticated: false };
  try { if (await safeStorage.isAsyncEncryptionAvailable() && fs.existsSync(file)) token = (await safeStorage.decryptStringAsync(fs.readFileSync(file))).result; } catch { /* An unreadable session requires a fresh login. */ }
  function changed(value) { profile=value; onProfile?.(value); return value; }
  async function persist() {
    const current = token;
    try {
      if (current && await safeStorage.isAsyncEncryptionAvailable()) {
        const encrypted = await safeStorage.encryptStringAsync(current);
        if (current !== token) return;
        fs.mkdirSync(directory,{recursive:true}); fs.writeFileSync(file+'.tmp',encrypted); fs.renameSync(file+'.tmp',file);
      } else if (current === token && fs.existsSync(file)) fs.unlinkSync(file);
    } catch { console.warn('로그인 상태를 저장하지 못했습니다. 다음 실행 시 다시 로그인해주세요.'); }
  }
  async function clear() { token=null; pending=null; changed({authenticated:false}); await persist(); }
  async function api(route,body,authorized=false) {
    let response;
    try { response=await request(new URL(route,base),{method:body===undefined?'GET':'POST',redirect:'error',headers:{...(body===undefined?{}:{'Content-Type':'application/json'}),...(authorized&&token?{Authorization:'Bearer '+token}:{})},body:body===undefined?undefined:JSON.stringify(body),signal:AbortSignal.timeout(12000)}); }
    catch { throw Object.assign(new Error('서버에 연결하지 못했어요. 잠시 후 다시 시도해주세요.'),{status:0}); }
    if(!response.ok) {
      let message='요청을 처리하지 못했어요. 다시 시도해주세요.';
      try { const data=await response.json(); if(typeof data.message==='string') message=data.message; } catch {}
      if(authorized&&response.status===401) await clear();
      throw Object.assign(new Error(message),{status:response.status});
    }
    return response.status===204?null:response.json();
  }
  async function state() {
    if(!token) return changed({authenticated:false});
    const previous=token;
    try { const value=await api('me',undefined,true);return previous===token?changed(value):profile; }
    catch(error) { if(error.status===401)return profile;throw error; }
  }
  async function handle(operation,payload={}) {
    if(operation==='state')return state();
    if(operation==='login') {
      const verifier=randomBytes(32).toString('base64url');
      const challenge=createHash('sha256').update(verifier).digest('hex');
      const attempt=await api('login-attempts',{challenge});
      if(!/^[a-f0-9-]{36}$/.test(attempt.attemptId))throw new Error('로그인을 시작하지 못했어요.');
      pending={id:attempt.attemptId,verifier};
      const url=new URL(base.pathname.replace(/api\/client\/$/,'auth/desktop/start'),base.origin);
      url.searchParams.set('attempt',attempt.attemptId);
      try { await openExternal(url.toString()); } catch { pending=null;throw new Error('기본 브라우저를 열지 못했어요.'); }
      return {pending:true};
    }
    if(operation==='poll') {
      const attempt=pending;if(!attempt)return {pending:false};
      let result;
      try { result=await api('login-attempts/'+attempt.id+'/exchange',{verifier:attempt.verifier}); }
      catch(error){if(pending===attempt)pending=null;throw error;}
      if(pending!==attempt)return {pending:false};
      if(result.pending)return result;
      if(typeof result.token!=='string'||!/^[A-Za-z0-9_-]{43}$/.test(result.token))throw new Error('로그인 결과를 확인하지 못했어요.');
      token=result.token;pending=null;await persist();return {pending:false,profile:await state()};
    }
    const decorationOperations = ['decorations','decoration-image','inventory-image','place-decoration','move-decoration','remove-decoration'];
    if(decorationOperations.includes(operation)) {
      const uuid = value => typeof value === 'string' && /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value);
      if(operation==='decorations') return api('farm/decorations',undefined,true);
      if(!uuid(payload.id)) throw new Error('Invalid decoration ID');
      if(operation==='inventory-image') return api('farm/inventory/'+payload.id+'/image',undefined,true);
      if(operation==='decoration-image') return api('farm/decorations/items/'+payload.id+'/image',undefined,true);
      if(operation==='place-decoration' || operation==='move-decoration') {
        if(typeof payload.position!=='string' || !payload.position.trim() || !Number.isFinite(Number(payload.position)) || Number(payload.position)<0 || Number(payload.position)>1) throw new Error('Invalid position');
      }
      if(operation==='place-decoration') {
        if(!uuid(payload.itemId)) throw new Error('Invalid item ID');
        return api('farm/decorations',{id:payload.id,itemId:payload.itemId,position:Number(payload.position)},true);
      }
      if(typeof payload.version!=='string' || !/^\d+$/.test(payload.version) || !Number.isSafeInteger(Number(payload.version))) throw new Error('Invalid placement version');
      if(operation==='move-decoration') return api('farm/decorations/'+payload.id+'/move',{position:Number(payload.position),version:Number(payload.version)},true);
      return api('farm/decorations/'+payload.id+'/remove',{version:Number(payload.version)},true);
    }
    if(['food-drops','drop-food','eat-food-drop'].includes(operation)) {
      const uuid = value => typeof value === 'string' && /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value);
      if(operation==='food-drops') return api('farm/animals/food-drops',undefined,true);
      if(!uuid(payload.id)) throw new Error('Invalid food drop ID');
      if(operation==='eat-food-drop') {
        if(!uuid(payload.animalId)) throw new Error('Invalid animal ID');
        return api('farm/animals/food-drops/'+payload.id+'/eat',{animalId:payload.animalId},true);
      }
      const ratio = value => typeof value==='string' && value.trim()!=='' && Number.isFinite(Number(value)) && Number(value)>=0 && Number(value)<=1;
      if(!uuid(payload.itemId)||!ratio(payload.position)||!ratio(payload.startY)) throw new Error('Invalid food drop');
      return api('farm/animals/food-drops',{id:payload.id,itemId:payload.itemId,position:Number(payload.position),startY:Number(payload.startY)},true);
    }
    if(['animal-care','care-item-image','care-shop','buy-care-item'].includes(operation)) {
      const uuid = value => typeof value === 'string' && /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value);
      if(operation==='care-shop') return api('farm/animals/shop',undefined,true);
      if(operation==='care-item-image') { if(!uuid(payload.id)) throw new Error('Invalid item ID'); return api('farm/animals/shop/'+payload.id+'/image',undefined,true); }
      if(operation==='buy-care-item') {
        if(!uuid(payload.itemId)||!uuid(payload.requestId)) throw new Error('Invalid purchase');
        return api('farm/animals/shop/buy',{itemId:payload.itemId,requestId:payload.requestId},true);
      }
      if(!uuid(payload.id)||!['feed','pet','heal','toy','grow'].includes(payload.action)|| (payload.itemId && !uuid(payload.itemId))) throw new Error('Invalid care action');
      return api('farm/animals/'+payload.id+'/'+payload.action,{itemId:payload.itemId||null},true);
    }
    if(operation==='shelter-animals') return api('shelter/animals',undefined,true);
    if(operation==='shelter-intakes') {
      const page=payload.page||'0';
      if(!/^\d{1,6}$/.test(page)) throw new Error('Invalid page');
      return api('shelter/intakes?page='+page,undefined,true);
    }
    if(operation==='release-animal') {
      if(typeof payload.id!=='string'||!/^[a-f0-9-]{36}$/i.test(payload.id)||typeof payload.reason!=='string'||!payload.reason.trim()||payload.reason.length>500) throw new Error('사유는 1~500자로 입력해주세요.');
      return api('shelter/intakes',{id:payload.id,reason:payload.reason},true);
    }
    if(operation==='animal-collection') return api('collection/animals',undefined,true);
    if(operation==='collection-animal-image') {
      if(typeof payload.id!=='string' || !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(payload.id)) throw new Error('Invalid animal ID');
      return api('collection/animals/'+payload.id+'/image',undefined,true);
    }
    if(operation==='owned-animals') return api('farm/animals',undefined,true);
    if(['shelter-animal-image','owned-animal-image','adopt-animal','name-animal'].includes(operation)) {
      if(typeof payload.id!=='string' || !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(payload.id)) throw new Error('Invalid animal ID');
      if(operation==='owned-animal-image') return api('farm/animals/'+payload.id+'/image',undefined,true);
      if(operation==='adopt-animal') return api('shelter/animals/'+payload.id+'/adopt',{},true);
      if(operation==='name-animal') {
        const name=typeof payload.name==='string'?payload.name.trim():'';
        if(!name||name.length>10) throw new Error('동물 이름은 1~10자로 입력해주세요.');
        return api('farm/animals/'+payload.id+'/name',{name},true);
      }
      return api('shelter/animals/'+payload.id+'/image',undefined,true);
    }
    if(operation==='floor')return api('floor',undefined,true);
    if(operation==='tiles')return api('farm/tiles',undefined,true);
    if(operation==='equip-tile'){
      if(typeof payload.id!=='string'||!/^[a-f0-9-]{36}$/.test(payload.id))throw new Error('타일을 확인해주세요.');
      return api('farm/tiles/'+payload.id+'/equip',{},true);
    }
    if(operation==='cancel'){pending=null;return null;}
    if(operation==='farm-name') {
      if(typeof payload.name!=='string'||!payload.name.trim()||payload.name.trim().length>10)throw new Error('농장 이름은 1~10자로 입력해주세요.');
      return changed(await api('farm',{name:payload.name},true));
    }
    if(operation==='logout'){const previous=token;try{if(previous)await api('logout',{},true);}finally{await clear();}return null;}
    throw new Error('지원하지 않는 요청입니다.');
  }
  return {handle,state,getProfile:()=>profile};
}
module.exports={createClientAuth};
