import {useLayoutEffect, useRef, useState} from 'react';
import type {ReactNode} from 'react';

/** Window width changes the view, never the farm's coordinates. */
export const FARM_WIDTH = 1200;

export default function FarmViewport({children, basketVisible = false}: {children: ReactNode; basketVisible?: boolean}) {
    const viewport = useRef<HTMLDivElement>(null);
    const [width, setWidth] = useState(FARM_WIDTH);
    const [offset, setOffset] = useState(0);
    const max = Math.max(0, FARM_WIDTH - width);
    const capture = () => window.desktop?.setClickThrough(false);
    function scrollTo(value: number) {
        const element = viewport.current;
        if (!element) return;
        element.scrollLeft = Math.max(0, Math.min(FARM_WIDTH - element.clientWidth, value));
        setOffset(element.scrollLeft);
    }
    useLayoutEffect(() => {
        const element = viewport.current!;
        let initialized = false;
        const observer = new ResizeObserver(() => {
            setWidth(element.clientWidth);
            if (!initialized) {
                element.scrollLeft = Math.max(0, (FARM_WIDTH - element.clientWidth) / 2);
                initialized = true;
            }
            setOffset(element.scrollLeft);
        });
        observer.observe(element);
        return () => observer.disconnect();
    }, []);
    return <>
        <div className="farm-viewport" ref={viewport} onScroll={event => setOffset(event.currentTarget.scrollLeft)}>
            <div className="farm-world">{children}</div>
        </div>
        {max > 0 && <nav className="farm-scroll" aria-label="농장 좌우 둘러보기" data-farm-control
                            onPointerEnter={capture} onFocusCapture={capture}
                            onWheel={event => scrollTo(offset + (event.deltaX || event.deltaY))}>
            <button type="button" aria-label="농장 왼쪽으로" disabled={offset <= 0}
                    onClick={() => scrollTo(offset - Math.max(100, width * 0.6))}>←</button>
            <input type="range" aria-label="농장 가로 스크롤" min={0} max={max} step={1} value={offset}
                   onChange={event => scrollTo(Number(event.target.value))}/>
            <button type="button" aria-label="농장 오른쪽으로" disabled={offset >= max}
                    onClick={() => scrollTo(offset + Math.max(100, width * 0.6))}>→</button>
            {basketVisible && <button type="button" className="farm-basket-jump"
                onClick={() => {
                    const element = viewport.current;
                    const basket = element?.querySelector('.farm-gifts:not(.friend-gifts) .farm-gift');
                    if (!element || !basket) return;
                    const bounds = basket.getBoundingClientRect();
                    scrollTo(element.scrollLeft + bounds.left - element.getBoundingClientRect().left + bounds.width / 2 - width / 2);
                }}>바구니 도착</button>}
        </nav>}
    </>;
}
