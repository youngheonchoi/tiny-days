import {useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import {friendsChanged} from '../api/friends';
import type {useFriendStatus} from '../api/friends';
import giftImage from '../assets/gift.png';
import Toast from '../ui/Toast';
import {friendGiftLayout} from './friend-gift-layout';

export default function FriendGifts({social, floorHeight, basketVisible}: {social: ReturnType<typeof useFriendStatus>; floorHeight: number; basketVisible: boolean}) {
    const [busy, setBusy]=useState(false), [notice,setNotice]=useState('');
    const lock=useRef(false);
    const host=useRef<HTMLDivElement>(null);
    const [width,setWidth]=useState(0);
    const [basketX,setBasketX]=useState(0);
    useEffect(()=>{
        if(!host.current) return;
        const update=()=>{
            const bounds=host.current?.getBoundingClientRect();
            if(!bounds) return;
            setWidth(bounds.width);
            const basket=document.querySelector('.farm-gifts:not(.friend-gifts) .farm-gift')?.getBoundingClientRect();
            setBasketX(basket ? basket.left+basket.width/2-bounds.left : bounds.width/2);
        };
        const observer=new ResizeObserver(update);
        observer.observe(host.current); return ()=>observer.disconnect();
    },[basketVisible]);
    return <>
        <div ref={host} className="farm-gifts friend-gifts" style={{bottom:floorHeight}} aria-label="친구가 보낸 선물">
            {friendGiftLayout(social.status?.gifts ?? [],width,basketVisible,basketX).map(g=><button key={g.id} className="farm-gift" data-farm-control style={{left:g.x,bottom:g.bottom-3}} disabled={busy}
                aria-label={`${g.sender}님이 보낸 ${g.toyName} 받기`} title={`${g.sender}님이 보낸 ${g.toyName} · 눌러서 가방에 받기`}
                onPointerEnter={()=>window.desktop?.setClickThrough(false)} onPointerLeave={()=>window.desktop?.setClickThrough(true)}
                onFocus={()=>window.desktop?.setClickThrough(false)} onBlur={()=>window.desktop?.setClickThrough(true)}
                onClick={async()=>{
                    if(lock.current) return; lock.current=true; setBusy(true); setNotice('');
                    try {await auth('friend-collect',{id:g.id}); setNotice(`${g.sender}님이 보낸 ${g.toyName}을(를) 가방에 받았어요.`); friendsChanged();}
                    catch(e) {setNotice((e as Error).message);}
                    finally {await social.refresh(); lock.current=false; setBusy(false);}
                }}><img src={giftImage} width="32" height="32" alt="" draggable={false}/></button>)}
        </div><Toast message={notice || social.error}/>
    </>;
}
