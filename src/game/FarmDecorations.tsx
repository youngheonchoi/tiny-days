import {useCallback, useEffect, useRef, useState} from 'react';
import {createPortal} from 'react-dom';
import type {PointerEvent} from 'react';
import {auth} from '../api/auth';
import type {FloorTile} from './FarmFloor';
import DecorationSprite from './DecorationSprite';

type Placement = { id: string; itemId: string; position: number; version: number };
type Item = {
    id: string;
    name: string;
    active: boolean;
    hasImage: boolean;
    quantity: string;
    placed: string;
    available: string;
    imageVersion: string
};
type State = { placements: Placement[]; items: Item[] };
const clamp = (value: number) => Math.max(0, Math.min(1, value));

export default function FarmDecorations({floorHeight, controlHost, disabled}: {
    floorHeight: number;
    controlHost: HTMLDivElement | null;
    disabled: boolean
}) {
    const root = useRef<HTMLDivElement>(null);
    const [state, setState] = useState<State>({placements: [], items: []});
    const [sprites, setSprites] = useState<Record<string, FloorTile>>({});
    const [editing, setEditing] = useState(false);
    const [pending, setPending] = useState<{ itemId: string; id: string } | null>(null);
    const [selected, setSelected] = useState<string | null>(null);
    const [ghost, setGhost] = useState(0.5);
    const [draft, setDraft] = useState<{ id: string; position: number } | null>(null);
    const [size, setSize] = useState({width: window.innerWidth, height: window.innerHeight});
    const [error, setError] = useState('');
    const [busy, setBusy] = useState(false);
    const [retry, setRetry] = useState(0);
    const sequence = useRef(0);
    const mutating = useRef(false);
    const mounted = useRef(false);
    const loadedVersions = useRef<Record<string, { version: string; retry: number }>>({});
    const drag = useRef<{ placement: Placement; offset: number; position: number; pointer: number } | null>(null);

    const refresh = useCallback(async () => {
        if (mutating.current) return;
        const current = ++sequence.current;
        try {
            const value = await auth<State>('decorations');
            if (mounted.current && current === sequence.current) setState(value);
        } catch (error) {
            if (mounted.current && current === sequence.current) setError((error as Error).message);
        }
    }, []);

    useEffect(() => {
        mounted.current = true;
        const visible = () => {
            void refresh();
        };
        const resize = () => setSize({width: window.innerWidth, height: window.innerHeight});
        const begin = async () => {
            const itemId = window.desktop ? await window.desktop.getPendingDecoration() : new URLSearchParams(location.search).get('place');
            if (!mounted.current || !itemId) return;
            setPending(previous => previous?.itemId === itemId ? previous : {itemId, id: crypto.randomUUID()});
            setSelected(null);
            setEditing(true);
            setGhost(0.5);
            void refresh();
        };
        const start = () => {
            void begin().catch(error => {
                if (mounted.current) setError((error as Error).message);
            });
        };
        void refresh();
        start();
        window.addEventListener('resize', resize);
        const unchange = window.desktop?.onDecorationsChanged(visible);
        const unplace = window.desktop?.onDecorationPlacement(start);
        return () => {
            mounted.current = false;
            ++sequence.current;
            window.removeEventListener('resize', resize);
            unchange?.();
            unplace?.();
        };
    }, [refresh]);

    useEffect(() => {
        const shell = root.current?.closest<HTMLElement>('.farm-shell');
        if (shell) shell.dataset.decorating = String(editing);
        window.desktop?.setFarmEditing(editing);
        return () => {
            if (shell) delete shell.dataset.decorating;
            window.desktop?.setFarmEditing(false);
        };
    }, [editing]);

    const needed = [...new Set([...state.placements.map(p => p.itemId), ...(pending ? [pending.itemId] : [])])]
            .sort().map(id => `${id}:${state.items.find(item => item.id === id)?.imageVersion || ''}`).join(',');
    useEffect(() => {
        let disposed = false;
        for (const entry of needed.split(',').filter(Boolean)) {
            const [id, version] = entry.split(':');
            const cached = loadedVersions.current[id];
            if (cached?.version === version && cached.retry === retry) continue;
            auth<FloorTile>('decoration-image', {id}).then(value => {
                if (!disposed) {
                    loadedVersions.current[id] = {version, retry};
                    setSprites(previous => ({...previous, [id]: value}));
                }
            }).catch(error => {
                if (!disposed) setError((error as Error).message);
            });
        }
        return () => {
            disposed = true;
        };
        // Cache by item AND catalog version; replacement uploads invalidate the sprite.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [needed, retry]);

    function dimensions(itemId: string) {
        const sprite = sprites[itemId];
        const width = sprite?.frameWidth || 32, height = sprite?.frameHeight || 16;
        const scale = Math.min(1, size.width / width, Math.max(1, size.height - floorHeight - 90) / height);
        return {width: width * scale, height: height * scale};
    }

    function cancelPending() {
        setPending(null);
        void window.desktop?.finishDecorationPlacement();
        if (!window.desktop) {
            const url = new URL(location.href);
            url.searchParams.delete('place');
            history.replaceState(null, '', url);
        }
    }

    async function mutate(operation: 'place-decoration' | 'move-decoration' | 'remove-decoration', payload: Record<string, string>) {
        if (mutating.current) return;
        mutating.current = true;
        ++sequence.current;
        setBusy(true);
        setError('');
        try {
            const value = await auth<State>(operation, payload);
            if (!mounted.current) return;
            setState(value);
            if (operation === 'place-decoration') cancelPending();
            if (operation === 'remove-decoration') setSelected(null);
        } catch (error) {
            if (mounted.current) setError((error as Error).message);
        } finally {
            mutating.current = false;
            if (mounted.current) {
                setBusy(false);
                setDraft(null);
                void refresh();
            }
        }
    }

    function positionAt(clientX: number, itemId: string, offset?: number) {
        const width = dimensions(itemId).width;
        const left = root.current?.getBoundingClientRect().left || 0;
        return clamp((clientX - left - (offset ?? width / 2)) / Math.max(1, size.width - width));
    }

    function pointerMove(event: PointerEvent<HTMLDivElement>) {
        if (drag.current) {
            const current = drag.current;
            current.position = positionAt(event.clientX, current.placement.itemId, current.offset);
            setDraft({id: current.placement.id, position: current.position});
        } else if (pending) setGhost(positionAt(event.clientX, pending.itemId));
    }

    function pointerUp(event: PointerEvent<HTMLDivElement>) {
        const current = drag.current;
        if (!current || event.pointerId !== current.pointer) return;
        drag.current = null;
        if (root.current?.hasPointerCapture(event.pointerId)) root.current.releasePointerCapture(event.pointerId);
        if (Math.abs(current.position - current.placement.position) > 0.000001)
            void mutate('move-decoration', {
                id: current.placement.id,
                position: String(current.position),
                version: String(current.placement.version)
            });
        else setDraft(null);
    }

    function stopDrag() {
        drag.current = null;
        setDraft(null);
    }

    function exitEditing() {
        const pointer = drag.current?.pointer;
        stopDrag();
        if (pointer !== undefined && root.current?.hasPointerCapture(pointer)) root.current.releasePointerCapture(pointer);
        cancelPending();
        setEditing(false);
        setSelected(null);
    }

    const selectedPlacement = state.placements.find(p => p.id === selected);
    const pendingItem = state.items.find(item => item.id === pending?.itemId);
    const canPlace = pendingItem?.active && pendingItem.hasImage && BigInt(pendingItem.available) > 0n;

    useEffect(() => {
        function key(event: globalThis.KeyboardEvent) {
            if (!editing || mutating.current) return;
            if (event.key === 'Escape') {
                event.preventDefault();
                exitEditing();
            }
        }

        window.addEventListener('keydown', key);
        window.addEventListener('blur', stopDrag);
        return () => {
            window.removeEventListener('keydown', key);
            window.removeEventListener('blur', stopDrag);
        };
    }, [editing]);

    return <div ref={root} className={`farm-decorations${editing ? ' is-editing' : ''}`}
                onContextMenu={event => {
                    if (!editing) return;
                    event.preventDefault();
                    if (!mutating.current) exitEditing();
                }}
                onPointerMove={pointerMove} onPointerUp={pointerUp} onPointerCancel={stopDrag}
                onLostPointerCapture={stopDrag}
                onPointerDown={event => {
                    if (event.target !== event.currentTarget || !editing || busy || event.button !== 0) return;
                    if (pending && canPlace && sprites[pending.itemId])
                        void mutate('place-decoration', {
                            id: pending.id,
                            itemId: pending.itemId,
                            position: String(positionAt(event.clientX, pending.itemId))
                        });
                    else setSelected(null);
                }}>
        {state.placements.map(placement => {
            const item = state.items.find(item => item.id === placement.itemId);
            const dimensionsForItem = dimensions(placement.itemId);
            const position = draft?.id === placement.id ? draft.position : placement.position;
            return <button key={placement.id} type="button"
                           className={`farm-decoration${selected === placement.id ? ' selected' : ''}`}
                           disabled={!editing || busy || !!pending} aria-label={`${item?.name || '장식'} 선택 및 이동`}
                           style={{
                               ...dimensionsForItem,
                               left: position * Math.max(0, size.width - dimensionsForItem.width),
                               bottom: floorHeight
                           }}
                           onPointerDown={event => {
                               if (!editing || busy || pending || event.button !== 0) return;
                               event.stopPropagation();
                               event.preventDefault();
                               setSelected(placement.id);
                               drag.current = {
                                   placement,
                                   offset: event.clientX - event.currentTarget.getBoundingClientRect().left,
                                   position: placement.position,
                                   pointer: event.pointerId
                               };
                               root.current?.setPointerCapture(event.pointerId);
                           }}
                           onFocus={() => setSelected(placement.id)}
                           onKeyDown={event => {
                               if (busy || pending || !['ArrowLeft', 'ArrowRight'].includes(event.key)) return;
                               event.preventDefault();
                               const step = (event.shiftKey ? 10 : 1) / Math.max(1, size.width - dimensionsForItem.width);
                               void mutate('move-decoration', {
                                   id: placement.id,
                                   position: String(clamp(placement.position + (event.key === 'ArrowLeft' ? -step : step))),
                                   version: String(placement.version)
                               });
                           }}>
                {sprites[placement.itemId] ? <DecorationSprite sprite={sprites[placement.itemId]}/> : editing ?
                        <span className="decoration-placeholder">?</span> : null}
            </button>;
        })}
        {editing && pending && sprites[pending.itemId] && <div className="decoration-ghost" style={{
            ...dimensions(pending.itemId),
            left: ghost * Math.max(0, size.width - dimensions(pending.itemId).width),
            bottom: floorHeight
        }}><DecorationSprite sprite={sprites[pending.itemId]}/></div>}
        {controlHost && createPortal(
                <button type="button" onPointerEnter={() => window.desktop?.setClickThrough(false)}
                        onFocus={() => window.desktop?.setClickThrough(false)} disabled={busy || disabled}
                        aria-pressed={editing} onClick={() => {
                    stopDrag();
                    if (editing) cancelPending();
                    setEditing(!editing);
                    setSelected(null);
                }}>{editing ? '완료' : '배치'}</button>,
                controlHost)}
        {editing && !error && <div className="decoration-help" role="status" data-farm-control>
            {busy ? '저장하는 중…' : pending ? `${pendingItem?.name || '장식'} · ${canPlace ? '바닥의 원하는 위치를 클릭해주세요.' : '배치 가능한 장식과 수량을 확인해주세요.'}` : '장식을 드래그해서 이동하거나 선택 후 회수해주세요.'} ·
            Esc / 우클릭으로 종료
            {selectedPlacement && !pending && <button disabled={busy} onClick={() => void mutate('remove-decoration', {
                id: selectedPlacement.id,
                version: String(selectedPlacement.version)
            })}>회수</button>}
            {pending && !busy && <button onClick={cancelPending}>취소</button>}
        </div>}
        {error && <div className="decoration-error" role="alert" data-farm-control
                       onPointerEnter={() => window.desktop?.setClickThrough(false)} onPointerLeave={() => {
            if (!editing) window.desktop?.setClickThrough(true);
        }}>{error} <button disabled={busy} onClick={() => {
                setError('');
                setRetry(n => n + 1);
                void refresh();
            }}>다시 불러오기
            </button>
        </div>}
    </div>;
}
