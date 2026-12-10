import {useLayoutEffect, useRef, useState} from 'react';
import type {CSSProperties, ReactNode} from 'react';
import basketImage from '../assets/animal-basket.png';

/** Window width changes the view, never the farm's coordinates. */
export const FARM_WIDTH = 1200;

export default function FarmViewport({children, basketVisible = false}: {children: ReactNode; basketVisible?: boolean}) {
    const viewport = useRef<HTMLDivElement>(null);
    const [width, setWidth] = useState(FARM_WIDTH);
    const [offset, setOffset] = useState(0);
    const [range, setRange] = useState<HTMLInputElement | null>(null);
    const [trackWidth, setTrackWidth] = useState(0);
    const [dragging, setDragging] = useState(false);
    const smoothTarget = useRef<number | null>(null);
    const max = Math.max(0, FARM_WIDTH - width);
    const capture = () => window.desktop?.setClickThrough(false);
    function scrollTo(value: number, smooth = false) {
        const element = viewport.current;
        if (!element) return;
        const left = Math.max(0, Math.min(FARM_WIDTH - element.clientWidth, value));
        const animate = smooth && !window.matchMedia('(prefers-reduced-motion: reduce)').matches;
        smoothTarget.current = animate ? left : null;
        element.scrollTo({left, behavior: animate ? 'smooth' : 'instant'});
        setOffset(element.scrollLeft);
    }
    function move(direction: number) {
        scrollTo((smoothTarget.current ?? viewport.current?.scrollLeft ?? offset) + direction * Math.max(100, width * 0.6), true);
    }
    useLayoutEffect(() => {
        if (!range) return;
        const observer = new ResizeObserver(() => setTrackWidth(range.clientWidth));
        observer.observe(range);
        return () => observer.disconnect();
    }, [range]);
    useLayoutEffect(() => {
        const element = viewport.current!;
        let initialized = false;
        const observer = new ResizeObserver(() => {
            smoothTarget.current = null;
            setWidth(element.clientWidth);
            if (!initialized) {
                element.scrollLeft = Math.max(0, (FARM_WIDTH - element.clientWidth) / 2);
                initialized = true;
            }
            setOffset(element.scrollLeft);
        });
        const settled = () => { smoothTarget.current = null; };
        element.addEventListener('scrollend', settled);
        observer.observe(element);
        return () => { observer.disconnect(); element.removeEventListener('scrollend', settled); };
    }, []);
    return <>
        <div className="farm-viewport" ref={viewport} onScroll={event => setOffset(event.currentTarget.scrollLeft)}>
            <div className="farm-world">{children}</div>
        </div>
        {max > 0 && <nav className="farm-scroll" aria-label="농장 좌우 둘러보기" data-farm-control data-dragging={dragging}
                            onPointerEnter={capture} onFocusCapture={capture}
                            onWheel={event => scrollTo((viewport.current?.scrollLeft ?? offset) + (event.deltaX || event.deltaY))}>
            <button type="button" aria-label="농장 왼쪽으로" disabled={offset <= 0}
                    onClick={() => move(-1)}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="m14 6-6 6 6 6"/></svg></button>
            <input ref={setRange} type="range" aria-label="농장 가로 스크롤" min={0} max={max} step={1} value={offset}
                   aria-valuetext={`농장 ${Math.round(offset / FARM_WIDTH * 100)}%부터 ${Math.round((offset + width) / FARM_WIDTH * 100)}%까지 보기`}
                   style={{'--farm-thumb-width': `${Math.max(16, trackWidth * width / FARM_WIDTH)}px`} as CSSProperties}
                   onPointerDown={() => { capture(); scrollTo(viewport.current?.scrollLeft ?? offset); setDragging(true); }}
                   onPointerUp={() => setDragging(false)} onPointerCancel={() => setDragging(false)}
                   onLostPointerCapture={() => setDragging(false)} onBlur={() => setDragging(false)}
                   onChange={event => scrollTo(Number(event.target.value))}/>
            <button type="button" aria-label="농장 오른쪽으로" disabled={offset >= max}
                    onClick={() => move(1)}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="m10 6 6 6-6 6"/></svg></button>
            {basketVisible && <button type="button" className="farm-basket-jump" aria-label="도착한 바구니로 이동" title="도착한 바구니로 이동"
                onClick={() => {
                    const element = viewport.current;
                    const basket = element?.querySelector('.farm-gifts:not(.friend-gifts) .farm-gift');
                    if (!element || !basket) return;
                    const bounds = basket.getBoundingClientRect();
                    scrollTo(element.scrollLeft + bounds.left - element.getBoundingClientRect().left + bounds.width / 2 - width / 2, true);
                }}><img src={basketImage} width="20" height="20" alt="" draggable={false}/></button>}
        </nav>}
    </>;
}
