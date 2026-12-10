// Run after npm run build: electron scripts/smoke-friends.cjs
// Isolated, hidden renderer smoke test. All account operations are in-memory fixtures.
const {app,BrowserWindow,ipcMain,session,nativeImage}=require('electron');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const http=require('node:http');
const root=path.resolve(__dirname,'..');
const output=path.join(root,'output','qa','friends');
fs.mkdirSync(output,{recursive:true});
app.setPath('userData',path.join(output,'electron-user-data'));
app.commandLine.appendSwitch('disable-gpu');
const ids=['11111111-1111-4111-8111-111111111111','22222222-2222-4222-8222-222222222222'];
const now=new Date().toISOString();
const reset=new Date(Math.floor(Date.now()/86400000)*86400000+86400000).toISOString();
const profile={authenticated:true,nickname:'테스트 농장주',farmName:'나의작은숲',farmGrade:'SPROUT',farmGradeName:'새싹',points:'120',animalCapacity:5};
const friends=ids.map((id,i)=>({id,nickname:i?'작은숲':'민수',farmName:i?'초록정원':'햇살가득',grade:i?'TREE':'SPROUT',greeted:false,gifted:false,petted:false,giftFull:false,available:true}));
const image=fs.readFileSync(path.join(root,'src','assets','gift.png'));
const imageSize=nativeImage.createFromBuffer(image).getSize();
const sprite={imageDataUrl:'data:image/png;base64,'+image.toString('base64'),imageWidth:imageSize.width,frameWidth:imageSize.width,frameHeight:imageSize.height,frameCount:1,fps:1};
const animalId='33333333-3333-4333-8333-333333333333';
const creature={id:animalId,ownedAnimalId:animalId,name:'초코',description:'테스트 동물',hasImage:true,active:true,fullness:100,health:100,intimacy:5,bubble:'PET',nextPetAt:null,nextCheckAt:new Date(Date.now()+3600000).toISOString(),toyItemId:null,canGrow:false,evolved:false,carePoints:10,petGain:1,canName:false,serverTime:now,walkEndsAt:null};
let visit=null, read=false, news=[], gifts=Array.from({length:5},(_,i)=>({id:`gift-${i}`,sender:i?'작은숲':'민수',toyName:'공 장난감',position:[.2,.35,.5,.65,.8][i]}));
let sendAttempts=0, homeOperations=0;
const windows=[];
const api=async(op,p={})=>{
    const f=friends.find(f=>f.id===p.id);
    if(op==='state')return profile;
    if(op==='friends')return {code:'ABCDEF0123456789',friends,requests:[{id:animalId,nickname:'새로운친구',incoming:true,available:true}],unread:!read,serverTime:now,nextResetAt:reset};
    if(op==='friend-status')return {unread:!read,gifts,serverTime:now,nextResetAt:reset};
    if(op==='friend-toys')return [{id:animalId,name:'공 장난감',available:'2',grade:'희귀'}];
    if(op==='friend-greet'){f.greeted=true;return null;}
    if(op==='friend-send'){
        sendAttempts++;
        if(p.id===ids[0]){f.giftFull=true;throw new Error('친구가 오늘 받을 수 있는 선물이 가득 찼어요.');}
        f.gifted=true;return null;
    }
    if(op==='friend-news')return {news,serverTime:now};
    if(op==='friend-read'){read=true;return null;}
    if(op==='friend-visit')return {memberId:p.id,nickname:f.nickname,farmName:f.farmName,grade:f.grade,floor:sprite,decorations:[],animals:[{state:creature,sprite}],petted:f.petted,serverTime:now};
    if(op==='friend-pet'){f.petted=true;creature.bubble=null;creature.nextPetAt=new Date(Date.now()+3600000).toISOString();return api('friend-visit',p);}
    if(op==='friend-collect'){gifts=gifts.filter(g=>g.id!==p.id);return null;}
    if(op==='floor'){homeOperations++;return sprite;}
    if(op==='decorations'){homeOperations++;return {placements:[],items:[]};}
    if(op==='owned-animals'){homeOperations++;return [];}
    if(op==='basket-visit')return {serverTime:now,arrivalAt:now,first:true,baskets:[]};
    if(op==='care-equipment')return [];
    throw new Error('Unexpected fixture operation: '+op);
};
ipcMain.handle('auth:request',async(_event,op,p)=>{try{return {ok:true,data:await api(op,p)};}catch(e){return {ok:false,status:409,message:e.message};}});
ipcMain.handle('dashboard:opacity',()=>100);
ipcMain.handle('dashboard:pending-friends',()=>false);
ipcMain.handle('farm:profile',()=>profile);
ipcMain.handle('farm:name',()=>profile.farmName);
ipcMain.handle('farm:get-visit',()=>visit);
ipcMain.handle('farm:pending-decoration',()=>null);
ipcMain.handle('farm:visit',(_event,id)=>{visit=id;return true;});
ipcMain.handle('farm:return-home',event=>{visit=null;event.sender.send('farm:visit-changed',null);});
for(const channel of ['farm:click-through','farm:editing','dashboard:set-opacity'])ipcMain.on(channel,()=>{});
const mime={'.html':'text/html','.js':'text/javascript','.css':'text/css','.png':'image/png','.svg':'image/svg+xml'};
const server=http.createServer((req,res)=>{
    const file=path.resolve(root,'dist','.'+new URL(req.url,'http://localhost').pathname);
    const target=path.extname(file)?file:path.join(root,'dist','index.html');
    if(!target.startsWith(path.join(root,'dist')+path.sep)||!fs.existsSync(target)){res.writeHead(404);res.end();return;}
    res.setHeader('Content-Type',mime[path.extname(target)]||'application/octet-stream');res.end(fs.readFileSync(target));
});
const evaluate=(win,code)=>win.webContents.executeJavaScript(code,true);
async function until(win,code){
    for(let i=0;i<100;i++){if(await evaluate(win,code))return;await new Promise(r=>setTimeout(r,50));}
    throw new Error('Renderer condition timed out: '+code);
}
async function click(win,selector){
    await until(win,`Boolean(document.querySelector(${JSON.stringify(selector)}))`);
    await evaluate(win,`document.querySelector(${JSON.stringify(selector)}).click()`);
}
async function capture(win,name){
    await new Promise(r=>setTimeout(r,500));
    fs.writeFileSync(path.join(output,name+'.png'),(await win.webContents.capturePage()).toPNG());
}
async function open(url,width,height){
    const win=new BrowserWindow({width,height,show:false,frame:false,webPreferences:{preload:path.join(root,'electron','preload.cjs'),contextIsolation:true,sandbox:true,offscreen:true,backgroundThrottling:false}});
    windows.push(win);
    await win.loadURL(url);
    await evaluate(win,"Object.defineProperty(document,'hidden',{configurable:true,get:()=>false}); document.dispatchEvent(new Event('visibilitychange'));");
    return win;
}
app.whenReady().then(async()=>{
    try {
        await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
        const origin='http://127.0.0.1:'+server.address().port;
        session.defaultSession.webRequest.onBeforeRequest((details,callback)=>callback({cancel:!details.url.startsWith(origin)&&!details.url.startsWith('data:')&&!details.url.startsWith('blob:')}));
        const dashboard=await open(origin+'/?menu=friends',1220,860);
        await until(dashboard,"document.querySelectorAll('.friend-row').length===2");
        await capture(dashboard,'01-list');
        await click(dashboard,'.friend-row:first-child .friend-icon-button');
        await until(dashboard,"document.querySelector('.friend-row:first-child .friend-icon-button').disabled");
        await click(dashboard,'.friend-row:first-child .friend-icon-button:nth-child(2)');
        await until(dashboard,"Boolean(document.querySelector('dialog[open] select'))");
        await capture(dashboard,'02-send-dialog');
        await click(dashboard,'dialog[open] .withdraw-actions .primary');
        await until(dashboard,"document.querySelector('dialog[open] .withdraw-actions .primary').disabled && document.querySelector('dialog[open]').innerText.includes('가득')");
        assert.equal(sendAttempts,1);
        await click(dashboard,'dialog[open] .withdraw-actions .secondary');
        await until(dashboard,"!document.querySelector('dialog[open]')");
        assert.equal(await evaluate(dashboard,"document.querySelector('.friend-row:first-child .friend-icon-button:nth-child(2)').disabled"),true);
        await click(dashboard,'.friend-row:nth-child(2) .friend-icon-button:nth-child(2)');
        await click(dashboard,'dialog[open] .withdraw-actions .primary');
        await until(dashboard,"!document.querySelector('dialog[open]')");
        assert.equal(friends[1].gifted,true);
        news=[{id:'news-1',actorId:ids[0],nickname:'민수',kind:'GREET',amount:10,createdAt:now,unread:true},
              {id:'news-2',actorId:ids[0],nickname:'민수',kind:'PET',animalName:'초코',amount:1,createdAt:now,unread:true},
              {id:'news-3',actorId:ids[1],nickname:'작은숲',kind:'GIFT',amount:0,giftId:'gift-1',pendingGift:true,createdAt:now,unread:true}];
        await click(dashboard,'[role=tab]:nth-child(2)');
        await until(dashboard,"document.querySelectorAll('.friend-news-row').length===2");
        assert.equal(read,true);await capture(dashboard,'03-news');
        await click(dashboard,'[role=tab]:first-child');
        await click(dashboard,'.friend-row:first-child .friend-icon-button:nth-child(3)');
        await until(dashboard,"!document.querySelector('.friend-row:first-child .friend-icon-button:nth-child(3)').disabled");
        assert.equal(visit,ids[0]);
        const farm=await open(origin+'/?view=farm',500,220);
        await until(farm,"document.querySelectorAll('.friend-farm .farm-animal').length===1");
        assert.equal(homeOperations,0,'Visiting must not mount or fetch the owner farm');
        assert.equal(await evaluate(farm,"Boolean(document.querySelector('.farm-feed-controls'))"),false);
        await capture(farm,'04-visit');
        await click(farm,'.friend-farm .farm-animal');
        await until(farm,"document.querySelector('.friend-visit-menu').innerText.includes('돌봄을 마쳤어요')");
        assert.equal(friends[0].petted,true);
        await click(farm,'.friend-visit-menu button:first-of-type');
        await until(farm,"document.querySelectorAll('.friend-gifts .farm-gift').length===5");
        await capture(farm,'05-five-gifts');
        await click(farm,'.friend-gifts .farm-gift');
        await until(farm,"document.querySelectorAll('.friend-gifts .farm-gift').length===4");
        assert.equal(gifts.length,4);assert.ok(homeOperations>0);
        console.log('Friends renderer smoke passed: list, greeting, failed/successful gifts, grouped news, visit, pet, return, five boxes and collection.');
        console.log('Screenshots: '+output);
        app.exit(0);
    } catch(e){console.error(e);app.exit(1);}
}).finally(()=>{for(const win of windows)if(!win.isDestroyed())win.destroy();server.close();});
