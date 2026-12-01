import { useCallback, useEffect, useRef, useState } from 'react';
import type { CSSProperties, RefObject } from 'react';
import { auth } from '../api/auth';
import type { CareAnimal, CareItem } from '../api/care';
import type { FloorTile } from './FarmFloor';
import DecorationSprite from './DecorationSprite';
import Toast from '../ui/Toast';
import { assignFood } from './food-motion';

export type FoodDrop = { id: string; itemId: string; position: number; startY: number; createdAt: string; landedAt: string; expiresAt: string };
type CareResult = { animals: CareAnimal[]; points: string; message: string };
type FoodState = { drops: FoodDrop[]; returned: number; care: CareResult | null };
export type FoodTarget = { id: string; position: number };
type Options = { animals: CareAnimal[]; items: CareItem[]; width: number; positions: RefObject<Map<string, number>>;
  onEaten: (animalId: string, result: CareResult) => void };

export function useFarmFeeding(options: Options) {
  const [drops, setDrops] = useState<FoodDrop[]>([]);
  const [targets, setTargets] = useState<Record<string, FoodTarget>>({});
  const [mode, setMode] = useState<'closed' | 'select' | 'drop'>('closed');
  const [selected, setSelected] = useState('');
  const [placing, setPlacing] = useState(false);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const latest = useRef(options); latest.current = options;
  const alive = useRef(false), generation = useRef(0), mutations = useRef(0);
  const polling = useRef(false);
  const queue = useRef(Promise.resolve());
  const claiming = useRef(new Set<string>());
  const availableDrops = useRef(drops); availableDrops.current = drops;
  const previous = useRef<Record<string, string>>({});
  const apply = useCallback((state: FoodState) => {
    if (!alive.current) return;
    availableDrops.current = state.drops;
    setDrops(state.drops);
    if (state.returned) {
      setMessage(`남은 먹이 ${state.returned}개를 가방으로 회수했어요.`);
      window.dispatchEvent(new Event('care-changed'));
    }
  }, []);
  const refresh = useCallback(async () => {
    if (!alive.current || polling.current || mutations.current || document.hidden) return;
    polling.current = true;
    const current = ++generation.current;
    try {
      const state = await auth<FoodState>('food-drops');
      if (alive.current && current === generation.current) { apply(state); setError(''); }
    } catch (e) { if (alive.current && current === generation.current) setError((e as Error).message); }
    finally { polling.current = false; }
  }, [apply]);
  useEffect(() => {
    alive.current = true; void refresh();
    const update = () => { void refresh(); };
    const timer = window.setInterval(update, 2500);
    document.addEventListener('visibilitychange', update);
    window.addEventListener('focus', update);
    const unsubscribe = window.desktop?.onAnimalsChanged(update);
    return () => { alive.current = false; generation.current++; clearInterval(timer); unsubscribe?.(); document.removeEventListener('visibilitychange', update); window.removeEventListener('focus', update); };
  }, [refresh]);
  useEffect(() => {
    if (!message) return;
    const timer = window.setTimeout(() => setMessage(''), 4500);
    return () => clearTimeout(timer);
  }, [message]);
  useEffect(() => {
    const shell = document.querySelector<HTMLElement>('.farm-shell');
    if (!shell) return;
    shell.dataset.feeding = String(mode === 'drop');
    const cancelEditing = () => {
      if (shell.dataset.decorating === 'true' || shell.dataset.adjusting === 'true') setMode('closed');
    };
    const observer = new MutationObserver(cancelEditing);
    observer.observe(shell, { attributes: true, attributeFilter: ['data-decorating', 'data-adjusting'] });
    cancelEditing();
    const cancel = (e: KeyboardEvent) => { if (e.key === 'Escape') setMode('closed'); };
    window.addEventListener('keydown', cancel);
    return () => { observer.disconnect(); delete shell.dataset.feeding; window.removeEventListener('keydown', cancel); };
  }, [mode]);
  useEffect(() => {
    const timer = window.setInterval(() => {
      const current = latest.current, now = Date.now();
      const eligible = current.animals.flatMap(a => {
        const x = current.positions.current.get(a.ownedAnimalId);
        return x === undefined ? [] : [{ id: a.ownedAnimalId, x, fullness: a.fullness }];
      });
      const active = availableDrops.current.filter(d => Date.parse(d.expiresAt) > now);
      const food = active.map(d => ({
        id: d.id, x: d.position * current.width, landed: now >= Date.parse(d.landedAt),
      }));
      const next = assignFood(eligible, food, previous.current); previous.current = next;
      // Build from one snapshot: an async meal response can remove a drop before
      // React evaluates a deferred state updater.
      const result: Record<string, FoodTarget> = {};
      for (const [animalId, dropId] of Object.entries(next)) {
        const drop = active.find(d => d.id === dropId);
        if (drop) result[animalId] = { id: dropId, position: drop.position };
      }
      setTargets(old => JSON.stringify(old) === JSON.stringify(result) ? old : result);
    }, 100);
    return () => clearInterval(timer);
  }, []);
  function enqueue(work: () => Promise<void>) {
    mutations.current++; generation.current++;
    const result = queue.current.then(() => { if (alive.current) return work(); }).catch(e => { if (alive.current) setError((e as Error).message); })
      .finally(() => { mutations.current--; if (!mutations.current && alive.current) { void refresh(); window.dispatchEvent(new Event('care-changed')); } });
    queue.current = result;
    return result;
  }
  const choose = (id: string) => { setSelected(id); setMode('drop'); setError(''); window.desktop?.setClickThrough(false); };
  const place = (position: number, startY: number) => {
    if (placing || mode !== 'drop') return;
    const item = latest.current.items.find(i => i.id === selected && i.type === 'FOOD' && BigInt(i.quantity) > 0n);
    if (!item) { setMode('select'); setError('먹이가 없어요. 다른 먹이를 선택해주세요.'); return; }
    setPlacing(true); setError('');
    const id = crypto.randomUUID();
    void enqueue(async () => {
      try {
        const state = await auth<FoodState>('drop-food', { id, itemId: item.id, position: String(position), startY: String(startY) });
        apply(state);
      } finally { if (alive.current) setPlacing(false); }
    });
  };
  const reach = (animalId: string, dropId: string) => {
    if (claiming.current.has(dropId)) return;
    claiming.current.add(dropId);
    void enqueue(async () => {
      try {
        // Another queued animal may already have eaten this drop.
        if (!availableDrops.current.some(d => d.id === dropId)) return;
        const state = await auth<FoodState>('eat-food-drop', { id: dropId, animalId });
        apply(state);
        if (state.care && alive.current) latest.current.onEaten(animalId, state.care);
      } finally { claiming.current.delete(dropId); }
    });
  };
  return { drops, targets, mode, selected, placing, error, message, choose, place, reach,
    toggle: () => { setMode(value => value === 'closed' ? 'select' : 'closed'); setError(''); }, cancel: () => setMode('closed') };
}

export function FarmFeedControls({ feeding, items, floorHeight }: { feeding: ReturnType<typeof useFarmFeeding>; items: CareItem[]; floorHeight: number }) {
  const [choice, setChoice] = useState('');
  const foods = items.filter(i => i.type === 'FOOD' && BigInt(i.quantity) > 0n);
  const selected = foods.some(i => i.id === choice) ? choice : foods[0]?.id || '';
  const capture = () => window.desktop?.setClickThrough(false);
  return <>
    <div className="farm-feed-control" data-farm-control onPointerEnter={capture}>
      <button type="button" aria-expanded={feeding.mode !== 'closed'} onClick={feeding.toggle}>{feeding.mode === 'closed' ? '먹이주기' : '먹이주기 취소'}</button>
    </div>
    {feeding.mode === 'select' && <section className="farm-feed-picker" data-farm-control aria-label="먹이 선택" onPointerEnter={capture}>
      <b>먹이 선택</b>{foods.length ? <div><select aria-label="농장에 놓을 먹이" value={selected} onChange={e => setChoice(e.target.value)}>
        {foods.map(i => <option key={i.id} value={i.id}>{i.name} · {i.quantity}개</option>)}
      </select><button onClick={() => feeding.choose(selected)}>선택</button></div> : <p>먹이가 없어요. 상점에서 먼저 구입해주세요.</p>}
      <small>선택 후 동물이 걷는 영역을 클릭하세요. 남은 먹이는 60초 뒤 자동 회수됩니다.</small>
    </section>}
    {feeding.mode === 'drop' && <div className="farm-food-zone" data-farm-control style={{ bottom: floorHeight }}
      aria-label="먹이를 떨어뜨릴 영역" onPointerEnter={capture}
      onContextMenu={e => { e.preventDefault(); feeding.cancel(); }}
      onClick={e => {
        const rect = e.currentTarget.getBoundingClientRect();
        if (rect.width <= 0 || rect.height <= 0) return;
        const x = Math.max(12, Math.min(rect.width - 12, e.clientX - rect.left));
        feeding.place(x / rect.width, Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height)));
      }}><span>{feeding.placing ? '먹이를 놓는 중…' : '클릭해서 먹이 놓기 · Esc / 우클릭으로 종료'}</span></div>}
    {feeding.error && <p className="farm-food-notice" role="alert">{feeding.error}</p>}
    <Toast message={feeding.error ? '' : feeding.message} />
  </>;
}

function FoodIcon({ item }: { item?: CareItem }) {
  const [image, setImage] = useState<FloorTile | null>(null);
  useEffect(() => {
    let disposed = false; setImage(null);
    if (item?.hasImage) auth<FloorTile>('care-item-image', { id: item.id }).then(sprite => {
      if (!disposed) setImage({ ...sprite, frameCount: 1 });
    }).catch(() => {});
    return () => { disposed = true; };
  }, [item?.id, item?.hasImage]);
  return image?.imageDataUrl ? <DecorationSprite sprite={image} /> : <span className="farm-food-placeholder" aria-hidden="true">●</span>;
}

export function FarmDroppedFood({ drops, items, floorHeight }: { drops: FoodDrop[]; items: CareItem[]; floorHeight: number }) {
  return <div className="farm-dropped-food" style={{ bottom: floorHeight }} aria-label="농장 바닥의 먹이">
    {drops.map(drop => <FoodPiece key={drop.id} drop={drop} item={items.find(i => i.id === drop.itemId)} />)}
  </div>;
}

function FoodPiece({ drop, item }: { drop: FoodDrop; item?: CareItem }) {
  const [delay] = useState(() => -Math.max(0, Date.now() - Date.parse(drop.createdAt)));
  return <span className="farm-food-piece" role="img" aria-label={item?.name || '먹이'}
    style={{ left: `${drop.position * 100}%`, '--food-start': `${(1 - drop.startY) * 100}%`, animationDelay: `${delay}ms` } as CSSProperties}>
    <FoodIcon item={item} />
  </span>;
}
