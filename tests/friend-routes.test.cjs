const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const {friendRoute} = require('../electron/friend-routes.cjs');
const {createClientAuth} = require('../electron/client-auth.cjs');
const id = '12345678-1234-4234-8234-123456789012';
const other = '87654321-1234-4234-8234-123456789012';

test('friend bridge uses explicit authenticated routes and ignores renderer-supplied rewards and ownership', async () => {
    const directory=fs.mkdtempSync(path.join(os.tmpdir(),'tiny-days-friends-'));
    const token='a'.repeat(43), calls=[];
    const safeStorage={isAsyncEncryptionAvailable:async()=>true,decryptStringAsync:async()=>({result:token})};
    try {
        fs.writeFileSync(path.join(directory,'client-session.enc'),'test encrypted session');
        const auth=await createClientAuth({directory,safeStorage,openExternal:async()=>{},request:async(url,options)=>{
            calls.push({path:new URL(url).pathname,options});
            if(new URL(url).pathname.endsWith('/me'))return new Response(JSON.stringify({authenticated:true,points:'10'}));
            return new Response(null,{status:204});
        }});
        await auth.handle('friend-send',{id,itemId:other,requestId:id,recipientId:other,senderId:other,points:'9999',quantity:'9999'});
        assert.equal(calls[0].path,`/api/client/friends/${id}/gift`);
        assert.equal(calls[0].options.headers.Authorization,'Bearer '+token);
        assert.deepEqual(JSON.parse(calls[0].options.body),{itemId:other,requestId:id});
        await auth.handle('friend-greet',{id,points:'9999'});
        assert.deepEqual(JSON.parse(calls[1].options.body),{});
        assert.equal(calls[2].path,'/api/client/me');
    } finally {fs.rmSync(directory,{recursive:true,force:true});}
});

test('friend routes reject path injection, missing IDs, arbitrary actions and invalid read cursors', () => {
    for(const action of ['friend-visit','friend-collect','friend-greet','friend-remove','friend-accept','friend-decline']) {
        for(const value of ['../me','//example.com',null,5])assert.throws(()=>friendRoute(action,{id:value}));
    }
    assert.throws(()=>friendRoute('friend-send',{id,itemId:other,requestId:'../logout'}));
    assert.throws(()=>friendRoute('friend-pet',{id,animalId:'../other'}));
    assert.throws(()=>friendRoute('friend-unknown',{id}));
    assert.throws(()=>friendRoute('friend-read',{through:'yesterday'}));
    assert.throws(()=>friendRoute('friend-request',{code:'../me'}));
    assert.deepEqual(friendRoute('friend-pet',{id,animalId:other}),{path:`friends/${id}/animals/${other}/pet`,body:{}});
    assert.deepEqual(friendRoute('friend-request',{code:' abcdef0123456789 '}),{path:'friends/requests',body:{code:'abcdef0123456789'}});
});
