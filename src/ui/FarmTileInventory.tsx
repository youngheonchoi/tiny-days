import {useEffect, useMemo, useRef, useState} from 'react';
import {createPortal} from 'react-dom';
import {auth} from '../api/auth';
import DecorationSprite from '../game/DecorationSprite';
import type {FloorTile} from '../game/FarmFloor';

type Category = 'DECORATION' | 'FLOOR' | 'TOY';
type Item = {
    id: string;
    code: string;
    name: string;
    category: Category;
    equipped: boolean;
    quantity: string;
    placed: string;
    available: string;
    description: string;
    active: boolean;
    hasImage: boolean;
    imageVersion: string;
    grade?: string;
    intimacyGain?: number
};
type Anchor = { id: string; element: HTMLButtonElement };
const categories: { code: Category; name: string }[] = [
    {code: 'DECORATION', name: '장식'}, {code: 'FLOOR', name: '바닥'},
    {code: 'TOY', name: '장난감'},
];
const format = (value: string) => BigInt(value).toLocaleString('ko-KR');
const isEquipped = (item: Item) => item.category === 'FLOOR' && item.equipped;
const images = new Map<string, Promise<FloorTile>>();

function ItemIcon({item}: { item: Item }) {
    const [sprite, setSprite] = useState<FloorTile | null>(null);
    const thumbnail = useMemo(() => sprite ? {...sprite, frameCount: 1} : null, [sprite]);
    useEffect(() => {
        let disposed = false;
        setSprite(null);
        if (!item.hasImage) return;
        const key = `${item.id}:${item.imageVersion}`;
        let request = images.get(key);
        if (!request) {
            for (const previous of images.keys()) if (previous.startsWith(item.id + ':')) images.delete(previous);
            request = auth<FloorTile>('inventory-image', {id: item.id});
            images.set(key, request);
            request.catch(() => {
                if (images.get(key) === request) images.delete(key);
            });
        }
        request.then(value => {
            if (!disposed) setSprite(value);
        }).catch(() => {
        });
        return () => {
            disposed = true;
        };
    }, [item.id, item.hasImage, item.imageVersion]);
    if (thumbnail && sprite?.imageDataUrl && sprite.frameWidth && sprite.frameHeight) {
        const scale = Math.min(52 / sprite.frameWidth, 48 / sprite.frameHeight, 3);
        return <span className="inventory-item-image"
                     style={{width: sprite.frameWidth * scale, height: sprite.frameHeight * scale}}><DecorationSprite
                sprite={thumbnail}/></span>;
    }
    return <svg className="inventory-item-fallback" viewBox="0 0 32 32" fill="none" stroke="currentColor"
                strokeWidth="2" aria-hidden="true">
        {item.category === 'DECORATION' ?
                <path d="M16 27V15M16 21C5 22 5 9 5 9s12-1 11 12ZM16 17C16 6 28 5 28 5s0 12-12 12Z"/>
                : item.category === 'FLOOR' ? <path d="m3 10 13-7 13 7-13 7-13-7Zm0 6 13 7 13-7M3 22l13 7 13-7"/>
                        : <>
                            <circle cx="16" cy="16" r="12"/>
                            <path d="M6 7c10 1 8 16 20 18M25 6C15 8 17 23 7 26"/>
                        </>}
    </svg>;
}

function ItemDetails({item, tooltip = false}: { item: Item; tooltip?: boolean }) {
    const decorationTooltip = tooltip && item.category === 'DECORATION';
    return <>
        {!decorationTooltip && (item.category === 'DECORATION' || item.category === 'TOY') &&
                <span className="inventory-item-type">{categories.find(category => category.code === item.category)?.name}</span>}
        <h3 className="toy-grade-name"
            data-toy-grade={item.category === 'TOY' ? item.grade : undefined}>{item.name}</h3>
        <p className="inventory-item-description">{item.description?.trim() || '-'}</p>
        <dl className="inventory-item-stats">
            {!decorationTooltip && <div>
                <dt>보유 수량</dt>
                <dd>{format(item.quantity)}개</dd>
            </div>}
            {item.category === 'DECORATION' && <>
                <div>
                    <dt>배치 중</dt>
                    <dd>{format(item.placed)}개</dd>
                </div>
                <div>
                    <dt>배치 가능</dt>
                    <dd>{format(item.available)}개</dd>
                </div>
            </>}
            {item.category === 'TOY' && <>
                <div>
                    <dt>등급</dt>
                    <dd>{item.grade || '일반'}</dd>
                </div>
                <div>
                    <dt>쓰다듬기 친밀도</dt>
                    <dd>+{item.intimacyGain ?? 1}%</dd>
                </div>
                <div>
                    <dt>장착 중</dt>
                    <dd>{format(item.placed)}개</dd>
                </div>
                <div>
                    <dt>장착 가능</dt>
                    <dd>{format(item.available)}개</dd>
                </div>
            </>}
        </dl>
        {!decorationTooltip && !item.active && <p className="inventory-unavailable">현재 사용이 중지된 아이템이에요.</p>}
    </>;
}

function panelPosition(anchor: Anchor, height: number) {
    const rect = anchor.element.getBoundingClientRect();
    const width = Math.min(260, window.innerWidth - 24);
    const right = rect.right + 12;
    const top = Math.max(12, Math.min(rect.top, window.innerHeight - height - 12));
    return {
        width,
        left: Math.max(12, right + width <= window.innerWidth - 12 ? right : rect.left - width - 12),
        top,
        maxHeight: window.innerHeight - top - 12
    };
}

export default function FarmTileInventory({onEquipToy}: { onEquipToy: (id: string) => void }) {
    const [items, setItems] = useState<Item[]>([]);
    const [loading, setLoading] = useState(true);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [category, setCategory] = useState<Category>('FLOOR');
    const [hover, setHover] = useState<Anchor | null>(null);
    const [selected, setSelected] = useState<Anchor | null>(null);
    const popup = useRef<HTMLDivElement>(null);
    const generation = useRef(0);
    const mutating = useRef(false);
    const alive = useRef(false);
    useEffect(() => {
        alive.current = true;

        async function refresh() {
            if (mutating.current) return;
            const current = ++generation.current;
            try {
                const value = await auth<Item[]>('tiles');
                if (alive.current && current === generation.current) {
                    setItems(value);
                    setError('');
                }
            } catch {
                if (alive.current && current === generation.current) setError('가방을 불러오지 못했어요.');
            } finally {
                if (alive.current && current === generation.current) setLoading(false);
            }
        }

        const visible = () => {
            if (!document.hidden) void refresh();
        };
        void refresh();
        const unsubscribe = window.desktop?.onInventoryChanged(visible);
        const timer = window.setInterval(visible, 30000);
        window.addEventListener('care-changed', visible);
        document.addEventListener('visibilitychange', visible);
        return () => {
            alive.current = false;
            ++generation.current;
            unsubscribe?.();
            clearInterval(timer);
            window.removeEventListener('care-changed', visible);
            document.removeEventListener('visibilitychange', visible);
        };
    }, []);

    useEffect(() => {
        function dismiss(event: globalThis.PointerEvent) {
            if (popup.current?.contains(event.target as Node) || selected?.element.contains(event.target as Node)) return;
            setSelected(null);
        }

        function key(event: globalThis.KeyboardEvent) {
            if (event.key === 'Escape') {
                selected?.element.focus();
                setSelected(null);
                setHover(null);
            }
        }

        const close = () => {
            setSelected(null);
            setHover(null);
        };
        const scroll = (event: Event) => {
            if (!popup.current?.contains(event.target as Node)) close();
        };
        const focus = selected ? window.setTimeout(() => popup.current?.querySelector<HTMLButtonElement>('.inventory-item-action:not(:disabled), .inventory-menu-close')?.focus(), 0) : undefined;
        document.addEventListener('pointerdown', dismiss);
        document.addEventListener('keydown', key);
        window.addEventListener('resize', close);
        window.addEventListener('scroll', scroll, true);
        return () => {
            document.removeEventListener('pointerdown', dismiss);
            document.removeEventListener('keydown', key);
            window.clearTimeout(focus);
            window.removeEventListener('resize', close);
            window.removeEventListener('scroll', scroll, true);
        };
    }, [selected]);

    async function interact(item: Item) {
        if (mutating.current || (item.category === 'TOY' && (!item.active || BigInt(item.available) <= 0n))) return;
        mutating.current = true;
        ++generation.current;
        setBusy(true);
        setError('');
        try {
            if (item.category === 'DECORATION') {
                if (window.desktop) {
                    if (!await window.desktop.startDecorationPlacement(item.id)) throw new Error('배치 가능한 장식과 수량을 확인해주세요.');
                } else {
                    const url = new URL(location.href);
                    url.searchParams.set('view', 'farm');
                    url.searchParams.set('place', item.id);
                    if (!window.open(url, '_blank')) throw new Error('팝업 차단을 해제해주세요.');
                }
            } else if (item.category === 'TOY') {
                onEquipToy(item.id);
            } else if (item.category === 'FLOOR') {
                const value = await auth<Item[]>('equip-tile', {id: item.id});
                if (alive.current) setItems(value);
            }
            if (alive.current) {
                setSelected(null);
                setHover(null);
            }
        } catch (error) {
            if (alive.current) setError((error as Error).message);
        } finally {
            mutating.current = false;
            if (alive.current) setBusy(false);
        }
    }

    const visibleItems = items.filter(item => item.category === category);
    const selectedItem = items.find(item => item.id === selected?.id);
    const hoveredItem = !selected ? items.find(item => item.id === hover?.id) : null;
    const compactAction = !!selectedItem;
    const canUse = selectedItem?.active && (selectedItem.category === 'FLOOR' ? !selectedItem.equipped : selectedItem.category === 'DECORATION' ? selectedItem.hasImage && BigInt(selectedItem.available) > 0n : selectedItem.category === 'TOY' && BigInt(selectedItem.available) > 0n);
    const actionLabel = selectedItem?.category === 'FLOOR' ? selectedItem.equipped ? '사용 중' : '적용' : selectedItem?.category === 'DECORATION' ? '배치하기' : '장착하기';

    return <section className="rpg-inventory" aria-label="가방" aria-busy={loading || busy}>
        <div className="inventory-categories" role="group" aria-label="아이템 종류">{categories.map(item =>
                <button key={item.code} className="secondary" aria-pressed={category === item.code} onClick={() => {
                    setCategory(item.code);
                    setSelected(null);
                    setHover(null);
                }}>{item.name}</button>
        )}</div>
        {error && <p className="inventory-error" role="alert">{error}</p>}
        {loading ? <p className="inventory-loading" role="status">불러오는 중…</p> : <>
            <ul className="inventory-slots" aria-label={`${categories.find(item => item.code === category)?.name} 아이템`}>
                {visibleItems.map(item => <li key={item.id}>
                    <button className={`inventory-slot${isEquipped(item) ? ' is-equipped' : ''}${selected?.id === item.id ? ' is-selected' : ''}`}
                            data-toy-grade={item.category === 'TOY' ? item.grade : undefined}
                            aria-label={`${item.name}, ${format(item.quantity)}개${isEquipped(item) ? ', 장착중' : ''}`}
                            aria-haspopup="dialog" aria-expanded={selected?.id === item.id}
                            aria-describedby={hoveredItem?.id === item.id ? 'inventory-tooltip' : undefined}
                            onMouseEnter={event => setHover({id: item.id, element: event.currentTarget})}
                            onMouseLeave={() => setHover(null)}
                            onFocus={event => setHover({id: item.id, element: event.currentTarget})}
                            onBlur={() => setHover(null)}
                            onClick={event => {
                                setHover(null);
                                setSelected(selected?.id === item.id ? null : {
                                    id: item.id,
                                    element: event.currentTarget
                                });
                            }}>
                        <ItemIcon item={item}/>
                        {isEquipped(item) && <span className="inventory-equipped-mark">장착중</span>}
                        {item.category !== 'FLOOR' &&
                                <span className="inventory-stack">{BigInt(item.quantity) > 9999n ? '9999+' : format(item.quantity)}</span>}
                    </button>
                </li>)}
                {Array.from({length: Math.max(0, 36 - visibleItems.length)}, (_, index) => <li key={`empty-${index}`}
                                                                                               aria-hidden="true"><span
                        className="inventory-slot is-empty"/></li>)}
            </ul>
        </>}
        {hover && hoveredItem && createPortal(<div id="inventory-tooltip" role="tooltip" className="inventory-tooltip"
                                                   style={panelPosition(hover, 260)}><ItemDetails item={hoveredItem}
                                                                                                  tooltip/>
        </div>, document.body)}
        {selected && selectedItem && createPortal(<div ref={popup} role="dialog" aria-label={`${selectedItem.name} 동작`}
                                                       className={`inventory-item-menu${compactAction ? ' inventory-placement-menu' : ''}`}
                                                       style={compactAction ? {
                                                           left: selected.element.getBoundingClientRect().left + selected.element.getBoundingClientRect().width / 2,
                                                           top: selected.element.getBoundingClientRect().bottom - 4,
                                                           transform: 'translate(-50%, -100%)'
                                                       } : panelPosition(selected, 330)}>
            {!compactAction && <>
                <button className="inventory-menu-close" aria-label="닫기" onClick={() => {
                    selected.element.focus();
                    setSelected(null);
                }}>×
                </button>
                <ItemDetails item={selectedItem}/></>}
            <button className="inventory-item-action" disabled={busy || !canUse}
                    onClick={() => void interact(selectedItem)}>{busy ? '처리 중…' : actionLabel}</button>
        </div>, document.body)}
    </section>;
}
