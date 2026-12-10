import Toast from '../ui/Toast';
import {useEffect, useRef, useState} from 'react';
import Phaser from 'phaser';
import {FarmScene} from './FarmScene';
import {auth} from '../api/auth';
import FarmFloor from './FarmFloor';
import FarmDecorations from './FarmDecorations';
import FarmAnimals from './FarmAnimals';
import FarmBaskets from './FarmBaskets';
import type {FloorTile} from './FarmFloor';
import FriendFarm from './FriendFarm';
import FriendGifts from './FriendGifts';
import {useFriendStatus} from '../api/friends';
import FarmViewport from './FarmViewport';

import useFarmWindowControls from './useFarmWindowControls';

export default function Farm() {
    const [visit, setVisit] = useState<string | null | undefined>(window.desktop ? undefined : new URLSearchParams(location.search).get('friend'));
    useEffect(() => {
        let disposed = false, changed = false;
        const unsubscribe = window.desktop?.onFarmVisit(id => {changed=true; setVisit(id);});
        window.desktop?.getFarmVisit().then(id => {if(!disposed && !changed) setVisit(id);}).catch(()=>{if(!disposed) setVisit(null);});
        return () => {disposed=true; unsubscribe?.();};
    }, []);
    if (visit === undefined) return null;
    if (visit) return <FriendFarm key={visit} id={visit} onHome={()=>{
        if(window.desktop) void window.desktop.returnHome();
        else { history.replaceState(null,'','/?view=farm'); setVisit(null); }
    }}/>;
    return <OwnFarm/>;
}

function OwnFarm() {
    const social = useFriendStatus();
    const [basketVisible, setBasketVisible] = useState(false);
    const host = useRef<HTMLDivElement>(null);
    const [feedControl, setFeedControl] = useState<HTMLDivElement | null>(null);
    const [decorationControl, setDecorationControl] = useState<HTMLDivElement | null>(null);
    const [error, setError] = useState('');
    const controls = useFarmWindowControls(setError);
    const [floor, setFloor] = useState<FloorTile | null>(null);
    const [floorError, setFloorError] = useState('');

    useEffect(() => {
        let disposed = false;
        let running = false;
        let refreshPending = false;

        async function refreshFloor() {
            if (disposed || document.hidden) return;
            if (running) {
                refreshPending = true;
                return;
            }
            running = true;
            try {
                const tile = await auth<FloorTile>('floor');
                if (!disposed) {
                    setFloor(tile);
                    setFloorError('');
                }
            } catch {
                if (!disposed) {
                    setFloorError('농장 바닥 이미지를 불러오지 못했어요. 농장을 다시 열어주세요.');
                }
            } finally {
                running = false;
                if (refreshPending) {
                    refreshPending = false;
                    void refreshFloor();
                }
            }
        }

        const onVisible = () => {
            void refreshFloor();
        };
        void refreshFloor();
        document.addEventListener('visibilitychange', onVisible);
        const unsubscribe = window.desktop?.onFloorChanged(onVisible);
        return () => {
            disposed = true;
            document.removeEventListener('visibilitychange', onVisible);
            unsubscribe?.();
        };
    }, []);

    useEffect(() => {
        if (!host.current) return;
        const game = new Phaser.Game({
            type: Phaser.AUTO,
            parent: host.current,
            transparent: true,
            antialias: true,
            scale: {mode: Phaser.Scale.RESIZE, width: window.innerWidth, height: window.innerHeight},
            scene: FarmScene,
            audio: {noAudio: true},
        });
        return () => {
            game.destroy(true);
        };
    }, []);

    return <div className="farm-shell" data-adjusting={controls.adjusting}>
        <div className="game-host" ref={host}/>
        <FarmViewport basketVisible={basketVisible}>
        {floor?.imageDataUrl && <FarmFloor tile={floor}/>}
        <FarmDecorations controlHost={decorationControl} disabled={controls.adjusting}
                         floorHeight={floor?.imageDataUrl ? floor.frameHeight || 0 : 0}/>
        <FarmAnimals controlHost={feedControl} floorHeight={floor?.imageDataUrl ? floor.frameHeight || 0 : 0}/>
        <FarmBaskets onDrop={setBasketVisible} floorHeight={floor?.imageDataUrl ? floor.frameHeight || 0 : 0}/>
        <FriendGifts social={social} basketVisible={basketVisible} floorHeight={floor?.imageDataUrl ? floor.frameHeight || 0 : 0}/>
        </FarmViewport>
        <aside className="farm-menu" aria-label="농장 메뉴" data-farm-control
               onPointerEnter={controls.enableControl} onPointerLeave={controls.leaveControl} onFocusCapture={controls.enableControl}>
            <div className="farm-menu-slot" ref={setFeedControl}/>
            <div className="farm-menu-slot" ref={setDecorationControl}/>
            <button type="button" title="대시보드 열기" onClick={() => window.desktop?.openDashboard()}>메뉴</button>
        </aside>
        {controls.handles}
        <Toast message={error || floorError}/>
    </div>;
}
