import {useEffect, useRef, useState} from 'react';
import type {KeyboardEvent, PointerEvent} from 'react';

type AdjustMode = 'move' | 'left' | 'right';

/** Own farms and visits share native window movement and resize controls. */
export default function useFarmWindowControls(onError: (message: string) => void) {
    const activePointer = useRef<number | null>(null);
    const [adjusting, setAdjusting] = useState(false);
    const enableControl = () => window.desktop?.setClickThrough(false);
    const leaveControl = () => {
        if (activePointer.current === null) window.desktop?.setClickThrough(true);
    };
    function finishAdjust() {
        if (activePointer.current === null) return;
        activePointer.current = null;
        setAdjusting(false);
        window.desktop?.endFarmAdjust().then(saved => {
            if (!saved) onError('배치를 저장하지 못했어요.');
        }).catch(() => onError('배치를 저장하지 못했어요.'));
    }
    function beginAdjust(event: PointerEvent<HTMLButtonElement>, mode: AdjustMode) {
        if (!window.desktop || event.button !== 0) return;
        event.preventDefault();
        event.currentTarget.setPointerCapture(event.pointerId);
        activePointer.current = event.pointerId;
        setAdjusting(true);
        window.desktop.beginFarmAdjust(mode).then(started => {
            if (!started) finishAdjust();
        }).catch(() => {
            onError('농장 이동을 시작하지 못했어요.');
            finishAdjust();
        });
    }
    function nudge(event: KeyboardEvent<HTMLButtonElement>, mode: AdjustMode) {
        if (!window.desktop || (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight')) return;
        event.preventDefault();
        const delta = (event.key === 'ArrowLeft' ? -1 : 1) * (event.shiftKey ? 40 : 10);
        window.desktop.nudgeFarm(mode, delta).then(saved => {
            if (!saved) onError('배치를 저장하지 못했어요.');
        }).catch(() => onError('배치를 저장하지 못했어요.'));
    }
    useEffect(() => {
        const release = () => {
            if (activePointer.current === null) return;
            activePointer.current = null;
            setAdjusting(false);
            window.desktop?.endFarmAdjust().catch(() => onError('배치를 저장하지 못했어요.'));
        };
        window.addEventListener('pointerup', release);
        window.addEventListener('pointercancel', release);
        window.addEventListener('blur', release);
        return () => {
            window.removeEventListener('pointerup', release);
            window.removeEventListener('pointercancel', release);
            window.removeEventListener('blur', release);
            if (activePointer.current !== null) window.desktop?.endFarmAdjust().catch(() => {});
            activePointer.current = null;
            window.desktop?.setClickThrough(true);
        };
    }, [onError]);
    function handle(mode: AdjustMode, label: string, className: string) {
        return <button className={className} data-farm-control aria-label={label} title={`${label} · 드래그 또는 좌우 방향키`}
                       onPointerEnter={enableControl} onPointerLeave={leaveControl} onFocus={enableControl} onBlur={leaveControl}
                       onPointerDown={event => beginAdjust(event, mode)} onPointerUp={finishAdjust}
                       onPointerCancel={finishAdjust} onLostPointerCapture={finishAdjust}
                       onKeyDown={event => nudge(event, mode)}><span aria-hidden="true"/></button>;
    }
    return {adjusting, enableControl, leaveControl, handles: <>
        {handle('left', '왼쪽 끝으로 농장 너비 조절', 'farm-resize farm-resize-left')}
        {handle('right', '오른쪽 끝으로 농장 너비 조절', 'farm-resize farm-resize-right')}
        {handle('move', '농장 좌우 이동', 'farm-move')}
    </>};
}
