import {useEffect, useRef, useState} from 'react';
import {createPortal} from 'react-dom';
import type {CSSProperties, RefObject} from 'react';
import {auth} from '../api/auth';
import type {CareAnimal, CareResult} from '../api/care';
import {assignFood, createFoodDrop, activeFoodDrops} from './food-motion';
import type {FoodDrop} from './food-motion';

export type FoodTarget = { id: string; position: number };
type Options = {
    animals: CareAnimal[]; width: number; positions: RefObject<Map<string, number>>;
    onEaten: (animalId: string, result: CareResult) => void
};

export function useFarmFeeding(options: Options) {
    const [drops, setDrops] = useState<FoodDrop[]>([]);
    const [targets, setTargets] = useState<Record<string, FoodTarget>>({});
    const [mode, setMode] = useState<'closed' | 'drop'>('closed');
    const [error, setError] = useState('');
    const [blocked, setBlocked] = useState(false);
    const latest = useRef(options);
    latest.current = options;
    const alive = useRef(false);
    const available = useRef<FoodDrop[]>([]);
    const claiming = useRef(new Map<string, string>());
    const previous = useRef<Record<string, string>>({});
    const queue = useRef(Promise.resolve());
    const update = (next: FoodDrop[]) => {
        available.current = next;
        setDrops(next);
    };
    useEffect(() => {
        alive.current = true;
        return () => {
            alive.current = false;
        };
    }, []);
    useEffect(() => {
        const shell = document.querySelector<HTMLElement>('.farm-shell');
        if (!shell) return;
        shell.dataset.feeding = String(mode === 'drop');
        const cancelEditing = () => {
            const unavailable = shell.dataset.decorating === 'true' || shell.dataset.adjusting === 'true';
            setBlocked(unavailable);
            if (unavailable) setMode('closed');
        };
        const observer = new MutationObserver(cancelEditing);
        observer.observe(shell, {attributes: true, attributeFilter: ['data-decorating', 'data-adjusting']});
        cancelEditing();
        const cancel = (e: KeyboardEvent) => {
            if (e.key === 'Escape') setMode('closed');
        };
        window.addEventListener('keydown', cancel);
        return () => {
            observer.disconnect();
            delete shell.dataset.feeding;
            window.removeEventListener('keydown', cancel);
        };
    }, [mode]);
    useEffect(() => {
        const timer = window.setInterval(() => {
            const current = latest.current, now = Date.now();
            const active = activeFoodDrops(available.current, now);
            if (active.length !== available.current.length) update(active);
            const eligible = current.animals.flatMap(a => {
                const x = current.positions.current.get(a.ownedAnimalId);
                return x === undefined || [...claiming.current.values()].includes(a.ownedAnimalId)
                        ? [] : [{id: a.ownedAnimalId, x, fullness: a.fullness}];
            });
            const next = assignFood(eligible, active.filter(d => !claiming.current.has(d.id)).map(d => ({
                id: d.id, x: d.position * current.width, landed: now >= d.landedAt,
            })), previous.current);
            previous.current = next;
            const result: Record<string, FoodTarget> = {};
            for (const [animalId, dropId] of Object.entries(next)) {
                const drop = active.find(d => d.id === dropId);
                if (drop) result[animalId] = {id: dropId, position: drop.position};
            }
            setTargets(old => JSON.stringify(old) === JSON.stringify(result) ? old : result);
        }, 100);
        return () => clearInterval(timer);
    }, []);
    const place = (position: number, startY: number) => {
        if (mode !== 'drop') return;
        update([...activeFoodDrops(available.current, Date.now()), createFoodDrop(crypto.randomUUID(), position, startY, Date.now())]);
        setError('');
    };
    const reach = (animalId: string, dropId: string) => {
        if (claiming.current.has(dropId) || [...claiming.current.values()].includes(animalId)
                || previous.current[animalId] !== dropId) return;
        claiming.current.set(dropId, animalId);
        queue.current = queue.current.then(async () => {
            if (!alive.current) return;
            const now = Date.now(), drop = available.current.find(d => d.id === dropId);
            const animal = latest.current.animals.find(a => a.ownedAnimalId === animalId);
            if (!drop || now < drop.landedAt || now >= drop.expiresAt || !animal || animal.fullness >= 100) return;
            const result = await auth<CareResult>('animal-care', {id: animalId, action: 'feed'});
            if (!alive.current) return;
            update(available.current.filter(d => d.id !== dropId));
            latest.current = {...latest.current, animals: result.animals};
            latest.current.onEaten(animalId, result);
            setError('');
        }).catch(e => {
            if (alive.current) {
                setError((e as Error).message);
                // A failed response may still have committed; reconcile only then.
                window.dispatchEvent(new Event('care-changed'));
            }
        })
                .finally(() => {
                    claiming.current.delete(dropId);
                });
    };
    return {
        drops, targets, mode, blocked, error, place, reach,
        toggle: () => {
            setMode(value => value === 'closed' ? 'drop' : 'closed');
            setError('');
            window.desktop?.setClickThrough(false);
        },
        cancel: () => setMode('closed')
    };
}

export function FarmFeedControls({feeding, floorHeight, controlHost}: {
    feeding: ReturnType<typeof useFarmFeeding>;
    floorHeight: number;
    controlHost: HTMLDivElement | null
}) {
    const capture = () => window.desktop?.setClickThrough(false);
    return <>
        {controlHost && createPortal(
                <button type="button" onPointerEnter={capture} onFocus={capture} disabled={feeding.blocked}
                        aria-pressed={feeding.mode === 'drop'}
                        onClick={feeding.toggle}>{feeding.mode === 'closed' ? '먹이' : '먹이 취소'}</button>,
                controlHost)}
        {feeding.mode === 'drop' && <div className="farm-food-zone" data-farm-control style={{bottom: floorHeight}}
                                         aria-label="먹이를 떨어뜨릴 영역" onPointerEnter={capture}
                                         onContextMenu={e => {
                                             e.preventDefault();
                                             feeding.cancel();
                                         }}
                                         onClick={e => {
                                             const rect = e.currentTarget.getBoundingClientRect();
                                             if (rect.width <= 0 || rect.height <= 0) return;
                                             feeding.place(Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width)),
                                                     Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height)));
                                         }}><span>클릭해서 먹이 놓기 · 30초 뒤 사라져요 · Esc / 우클릭으로 종료</span></div>}
        {feeding.error && <p className="farm-food-notice" role="alert">{feeding.error}</p>}
    </>;
}

export function FarmDroppedFood({drops, floorHeight}: { drops: FoodDrop[]; floorHeight: number }) {
    return <div className="farm-dropped-food" style={{bottom: floorHeight}} aria-label="농장 바닥의 먹이">
        {drops.map(drop => <FoodPiece key={drop.id} drop={drop}/>)}
    </div>;
}

function FoodPiece({drop}: { drop: FoodDrop }) {
    const [delay] = useState(() => -Math.max(0, Date.now() - drop.createdAt));
    return <span className="farm-food-piece" role="img" aria-label="먹이"
                 style={{
                     left: (drop.position * 100) + '%',
                     '--food-start': ((1 - drop.startY) * 100) + '%',
                     animationDelay: delay + 'ms'
                 } as CSSProperties}/>;
}
