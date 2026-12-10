import {useCallback, useEffect, useRef, useState} from 'react';
import Phaser from 'phaser';
import {FarmScene} from './FarmScene';
import {auth} from '../api/auth';
import {friendsChanged} from '../api/friends';
import type {FriendVisit} from '../api/friends';
import {animalAt} from '../api/care-clock';
import FarmFloor from './FarmFloor';
import DecorationSprite from './DecorationSprite';
import FarmAnimalSprite from './FarmAnimalSprite';
import Toast from '../ui/Toast';
import FarmViewport, {FARM_WIDTH} from './FarmViewport';

export default function FriendFarm({id,onHome}: {id: string; onHome: () => void}) {
    const [visit,setVisit]=useState<FriendVisit | null>(null), [error,setError]=useState(''), [notice,setNotice]=useState('');
    const [size,setSize]=useState({width:window.innerWidth,height:120});
    const [viewport,setViewport]=useState({width:FARM_WIDTH,height:window.innerHeight});
    const [clock,setClock]=useState(performance.now());
    const [received,setReceived]=useState(performance.now());
    const [busy,setBusy]=useState(false);
    const mutating=useRef(false), alive=useRef(true), sequence=useRef(0);
    const host=useRef<HTMLDivElement>(null), animalHost=useRef<HTMLDivElement>(null);
    const refresh=useCallback(async()=>{
        if(mutating.current) return;
        const current=++sequence.current;
        try {const v=await auth<FriendVisit>('friend-visit',{id}); if(alive.current && current===sequence.current){setVisit(v); setReceived(performance.now()); setClock(performance.now()); setError('');}}
        catch(e){if(alive.current && current===sequence.current){setVisit(null); setError((e as Error).message);}}
    },[id]);
    useEffect(()=>{
        alive.current=true; void refresh();
        const update=()=>{if(!document.hidden) void refresh();};
        window.addEventListener('focus',update); window.addEventListener('online',update); document.addEventListener('visibilitychange',update);
        const timer=window.setInterval(()=>setClock(performance.now()),1000);
        return ()=>{alive.current=false; sequence.current++; clearInterval(timer); window.removeEventListener('focus',update); window.removeEventListener('online',update); document.removeEventListener('visibilitychange',update);};
    },[refresh]);
    const profile=visit ? {authenticated:true,farmName:visit.farmName,farmGrade:visit.grade} : null;
    useEffect(()=>{
        if(!host.current || !profile) return;
        const game=new Phaser.Game({type:Phaser.AUTO,parent:host.current,transparent:true,antialias:true,
            scale:{mode:Phaser.Scale.RESIZE,width:window.innerWidth,height:window.innerHeight},scene:new FarmScene(profile),audio:{noAudio:true}});
        return ()=>{game.destroy(true); window.desktop?.setClickThrough(true);};
    },[visit?.farmName,visit?.grade]);
    useEffect(()=>{
        if(!animalHost.current) return;
        const observer=new ResizeObserver(([e])=>setSize({width:e.contentRect.width,height:e.contentRect.height}));
        observer.observe(animalHost.current); return ()=>observer.disconnect();
    },[]);
    useEffect(()=>{
        const resize=()=>setViewport({width:FARM_WIDTH,height:window.innerHeight});
        window.addEventListener('resize',resize); return ()=>window.removeEventListener('resize',resize);
    },[]);
    const floorHeight=visit?.floor?.imageDataUrl ? visit.floor.frameHeight || 0 : 0;
    const visible=visit?.animals.filter(a=>a.sprite?.imageDataUrl) ?? [];
    return <div className="farm-shell friend-farm">
        <div className="game-host" ref={host}/>
        <FarmViewport>
        {visit?.floor?.imageDataUrl && <FarmFloor tile={visit.floor}/>}
        <div className="farm-decorations" aria-hidden="true">{visit?.decorations.filter(d=>d.sprite?.imageDataUrl).map(d=>{
            const fw=d.sprite!.frameWidth || 32, fh=d.sprite!.frameHeight || 16;
            const scale=Math.min(1,viewport.width/fw,Math.max(1,viewport.height-floorHeight-90)/fh);
            const width=fw*scale,height=fh*scale;
            return <div className="farm-decoration" key={d.id} style={{left:d.position*Math.max(0,viewport.width-width),bottom:floorHeight,width,height}}><DecorationSprite sprite={d.sprite!}/></div>;
        })}</div>
        <div className="farm-animals" ref={animalHost} style={{bottom:floorHeight}} aria-label="친구 농장 동물">
            {visible.map((entry,index)=>{
                const a=animalAt(entry.state,Date.parse(visit!.serverTime)+Math.max(0,clock-received));
                const sprite=entry.sprite!; const fw=sprite.frameWidth || 64,fh=sprite.frameHeight || 64;
                const scale=Math.min(1,64/fw,Math.max(1,Math.min(72,size.height-36))/fh);
                return <FarmAnimalSprite key={a.ownedAnimalId+':'+a.id} name={a.name} sprite={sprite} width={fw*scale} height={fh*scale} areaWidth={size.width}
                    initialPosition={(index+0.5)/visible.length} bubble={a.bubble} onFoodReached={()=>{}} onPosition={()=>{}}
                    onPet={()=>{
                        if(mutating.current || visit!.petted || a.bubble!=='PET') return;
                        mutating.current=true; sequence.current++; setBusy(true); setError(''); setNotice('');
                        void auth<FriendVisit>('friend-pet',{id,animalId:a.ownedAnimalId}).then(v=>{
                            if(!alive.current) return; setVisit(v); setReceived(performance.now()); setClock(performance.now()); setNotice(`${a.name}를 쓰다듬고 10포인트를 받았어요.`); friendsChanged();
                        }).catch(e=>{if(alive.current) setError((e as Error).message);}).finally(()=>{mutating.current=false; if(alive.current){setBusy(false); void refresh();}});
                    }}/>;
            })}
        </div>
        </FarmViewport>
        <aside className="farm-menu friend-visit-menu" data-farm-control onPointerEnter={()=>window.desktop?.setClickThrough(false)} onPointerLeave={()=>window.desktop?.setClickThrough(true)} onFocusCapture={()=>window.desktop?.setClickThrough(false)}>
            <span>{visit ? `${visit.nickname}님의 ${visit.farmName} 농장` : error?'방문할 수 없는 농장':'농장을 불러오는 중…'}</span>
            <small>{visit?.petted?'오늘 이 농장에서 돌봄을 마쳤어요':busy?'쓰다듬는 중…':'하트가 뜬 동물 한 마리를 쓰다듬어 주세요 · +10P'}</small>
            <button onClick={onHome} disabled={busy}>내 농장으로</button>
            <button onClick={()=>void refresh()} disabled={busy}>새로고침</button>
        </aside>
        <Toast message={error || notice}/>
    </div>;
}
