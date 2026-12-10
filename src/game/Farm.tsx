import Toast from '../ui/Toast';
import {useEffect, useRef, useState} from 'react';
import type {PointerEvent, KeyboardEvent} from 'react';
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

type AdjustMode = 'move' | 'left' | 'right';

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
    const activePointer = useRef<number | null>(null);
    const [adjusting, setAdjusting] = useState(false);
    const [feedControl, setFeedControl] = useState<HTMLDivElement | null>(null);
    const [decorationControl, setDecorationControl] = useState<HTMLDivElement | null>(null);
    const [error, setError] = useState('');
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

    function enableControl() {
        window.desktop?.setClickThrough(false);
    }

    function leaveControl() {
        if (activePointer.current === null) window.desktop?.setClickThrough(true);
    }

    function finishAdjust() {
        if (activePointer.current === null) return;
        activePointer.current = null;
        setAdjusting(false);
        window.desktop?.endFarmAdjust().then((saved) => {
            if (!saved) setError('배치를 저장하지 못했어요.');
        }).catch(() => setError('배치를 저장하지 못했어요.'));
    }

    function beginAdjust(event: PointerEvent<HTMLButtonElement>, mode: AdjustMode) {
        if (!window.desktop || event.button !== 0) return;
        event.preventDefault();
        event.currentTarget.setPointerCapture(event.pointerId);
        activePointer.current = event.pointerId;
        setAdjusting(true);
        setError('');
        window.desktop.beginFarmAdjust(mode).then((started) => {
            if (!started) finishAdjust();
        }).catch(() => {
            setError('농장 이동을 시작하지 못했어요.');
            finishAdjust();
        });
    }

    function nudge(event: KeyboardEvent<HTMLButtonElement>, mode: AdjustMode) {
        if (!window.desktop || (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight')) return;
        event.preventDefault();
        const delta = (event.key === 'ArrowLeft' ? -1 : 1) * (event.shiftKey ? 40 : 10);
        window.desktop.nudgeFarm(mode, delta).then((saved) => {
            if (!saved) setError('배치를 저장하지 못했어요.');
        }).catch(() => setError('배치를 저장하지 못했어요.'));
    }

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
        const release = () => {
            if (activePointer.current === null) return;
            activePointer.current = null;
            setAdjusting(false);
            window.desktop?.endFarmAdjust().catch(() => setError('배치를 저장하지 못했어요.'));
        };
        window.addEventListener('pointerup', release);
        window.addEventListener('pointercancel', release);
        window.addEventListener('blur', release);
        return () => {
            window.removeEventListener('pointerup', release);
            window.removeEventListener('pointercancel', release);
            window.removeEventListener('blur', release);
            if (activePointer.current !== null) window.desktop?.endFarmAdjust().catch(() => {
            });
            activePointer.current = null;
            window.desktop?.setClickThrough(true);
            game.destroy(true);
        };
    }, []);

    function handle(mode: AdjustMode, label: string, className: string) {
        return <button className={className} data-farm-control aria-label={label} title={`${label} · 드래그 또는 좌우 방향키`}
                       onPointerEnter={enableControl} onPointerLeave={leaveControl} onFocus={enableControl}
                       onBlur={leaveControl}
                       onPointerDown={(event) => beginAdjust(event, mode)} onPointerUp={finishAdjust}
                       onPointerCancel={finishAdjust} onLostPointerCapture={finishAdjust}
                       onKeyDown={(event) => nudge(event, mode)}><span aria-hidden="true"/></button>;
    }

    return <div className="farm-shell" data-adjusting={adjusting}>
        <div className="game-host" ref={host}/>
        <FarmViewport basketVisible={basketVisible}>
        {floor?.imageDataUrl && <FarmFloor tile={floor}/>}
        <FarmDecorations controlHost={decorationControl} disabled={adjusting}
                         floorHeight={floor?.imageDataUrl ? floor.frameHeight || 0 : 0}/>
        <FarmAnimals controlHost={feedControl} floorHeight={floor?.imageDataUrl ? floor.frameHeight || 0 : 0}/>
        <FarmBaskets onDrop={setBasketVisible} floorHeight={floor?.imageDataUrl ? floor.frameHeight || 0 : 0}/>
        <FriendGifts social={social} basketVisible={basketVisible} floorHeight={floor?.imageDataUrl ? floor.frameHeight || 0 : 0}/>
        </FarmViewport>
        <aside className="farm-menu" aria-label="농장 메뉴" data-farm-control
               onPointerEnter={enableControl} onPointerLeave={leaveControl} onFocusCapture={enableControl}>
            <div className="farm-menu-slot" ref={setFeedControl}/>
            <div className="farm-menu-slot" ref={setDecorationControl}/>
            <button type="button" title="대시보드 열기" onClick={() => window.desktop?.openDashboard()}>메뉴</button>
            <button type="button" title="친구 메뉴 열기" onClick={()=>{if(window.desktop) void window.desktop.openFriends(); else location.href='/?menu=friends';}}>친구 {social.status?.unread && <span className="friend-dot" aria-label="새 소식"/>}</button>
        </aside>
        {handle('left', '왼쪽 끝으로 농장 너비 조절', 'farm-resize farm-resize-left')}
        {handle('right', '오른쪽 끝으로 농장 너비 조절', 'farm-resize farm-resize-right')}
        {handle('move', '농장 좌우 이동', 'farm-move')}
        <Toast message={error || floorError}/>
    </div>;
}
