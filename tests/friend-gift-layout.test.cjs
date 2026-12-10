const {test}=require('node:test');
const assert=require('node:assert/strict');

test('five persistent gifts stay clickable at minimum farm width, alongside an animal basket and after resize',async()=>{
    const {friendGiftLayout}=await import('../src/game/friend-gift-layout.ts');
    const gifts=[0.2,0.35,0.5,0.65,0.8].map((position,i)=>({id:String(i),position}));
    for(const width of [276,500,1200])for(const basket of [true,false]){
        const layout=friendGiftLayout(gifts,width,basket);
        assert.equal(layout.length,5);
        for(const g of layout){
            assert.ok(g.x>=22 && g.x<=width-22);
            if(basket && g.bottom===0)assert.ok(Math.abs(g.x-width/2)>=48);
            for(const other of layout)if(other.id!==g.id && g.bottom===other.bottom)assert.ok(Math.abs(g.x-other.x)>=48);
        }
        assert.deepEqual(layout,friendGiftLayout(gifts,width,basket));
    }
    assert.deepEqual(gifts.map(g=>g.position),[0.2,0.35,0.5,0.65,0.8]);
});
