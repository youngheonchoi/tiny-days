import {useCallback, useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import type {CareAnimal} from '../api/care';
import {animalAt} from '../api/care-clock';
import AnimalCard from './AnimalCard';
import {AnimalStats} from './AnimalActions';
import Toast from './Toast';

type Place = {id: string; name: string; description: string; dropChance: number; fullnessCost: number; intimacyGain: number; durationMinutes: number; experienceReward: number; hasThumbnail: boolean; version: number};
type WalkState = {
    serverTime: string; places: Place[]; animals: CareAnimal[];
};

function WalkThumbnail({place, onError}: {place: Place; onError: (message: string) => void}) {
    const [image, setImage] = useState<string | null>(null);
    useEffect(() => {
        let alive = true;
        setImage(null);
        if (place.hasThumbnail) void auth<{image: string}>('walk-thumbnail', {id: place.id})
            .then(value => { if (alive) setImage(value.image); })
            .catch(() => { if (alive) onError('산책 썸네일을 불러오지 못했어요. 다시 확인해주세요.'); });
        return () => { alive = false; };
    }, [place, onError]);
    return <span className="walk-place-thumbnail" aria-hidden="true">
        {image && <img src={image} alt=""/>}
    </span>;
}

export default function AnimalWalks() {
    const [data, setData] = useState<WalkState | null>(null);
    const [placeId, setPlaceId] = useState('');
    const [loading, setLoading] = useState(true);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [message, setMessage] = useState('');
    const [tick, setTick] = useState(() => performance.now());
    const alive = useRef(false), lock = useRef(false), generation = useRef(0);
    const receivedAt = useRef(performance.now());
    const requests = useRef(new Map<string, string>());
    const receive = useCallback((value: WalkState) => {
        receivedAt.current = performance.now();
        setTick(receivedAt.current);
        setData(value);
    }, []);
    const refresh = useCallback(async () => {
        if (lock.current) return;
        const current = ++generation.current;
        try {
            const value = await auth<WalkState>('walk-state');
            if (alive.current && current === generation.current) {
                receive(value); setError('');
                window.dispatchEvent(new Event('profile-refresh'));
            }
        } catch (e) {
            if (alive.current && current === generation.current) setError((e as Error).message);
        } finally {
            if (alive.current && current === generation.current) setLoading(false);
        }
    }, [receive]);
    useEffect(() => {
        alive.current = true;
        void refresh();
        const update = () => { if (!document.hidden) void refresh(); };
        window.addEventListener('focus', update);
        window.addEventListener('online', update);
        document.addEventListener('visibilitychange', update);
        const unsubscribe = window.desktop?.onAnimalsChanged(update);
        const timer = window.setInterval(() => { if (!document.hidden) setTick(performance.now()); }, 1000);
        return () => {
            alive.current = false; generation.current++;
            window.removeEventListener('focus', update);
            window.removeEventListener('online', update);
            document.removeEventListener('visibilitychange', update);
            unsubscribe?.(); window.clearInterval(timer);
        };
    }, [refresh]);
    useEffect(() => {
        if (!data) return;
        const deadlines = data.animals.filter(a => a.walkEndsAt).map(a => Date.parse(a.walkEndsAt!));
        if (!deadlines.length) return;
        const now = Date.parse(data.serverTime) + performance.now() - receivedAt.current;
        const timer = window.setTimeout(() => { if (!document.hidden) void refresh(); }, Math.max(50, Math.min(...deadlines) - now + 50));
        return () => window.clearTimeout(timer);
    }, [data, refresh]);

    const place = data?.places.find(p => p.id === placeId) ?? data?.places[0];
    const now = data ? Date.parse(data.serverTime) + Math.max(0, tick - receivedAt.current) : 0;
    async function returnEarly(animal: CareAnimal) {
        if (!animal.walkEndsAt || lock.current) return;
        lock.current = true; generation.current++; setBusy(true); setError(''); setMessage('');
        try {
            const value = await auth<WalkState>('walk-return', {id: animal.ownedAnimalId, endsAt: animal.walkEndsAt});
            if (alive.current) receive(value);
            window.dispatchEvent(new Event('care-changed'));
        } catch (e) {
            if (alive.current) setError((e as Error).message);
        } finally {
            lock.current = false;
            if (alive.current) { setBusy(false); setLoading(false); }
        }
    }
    async function start(animal: CareAnimal) {
        if (!place || lock.current) return;
        lock.current = true; generation.current++; setBusy(true); setError(''); setMessage('');
        const key = animal.ownedAnimalId + ':' + place.id;
        if (!requests.current.has(key)) requests.current.set(key, crypto.randomUUID());
        try {
            const value = await auth<WalkState>('walk-start', {id: animal.ownedAnimalId, placeId: place.id, requestId: requests.current.get(key)!});
            if (alive.current) { receive(value); setMessage(`${animal.name}, 산책 잘 다녀와!`); }
            requests.current.delete(key);
            window.dispatchEvent(new Event('care-changed'));
        } catch (e) {
            if (alive.current) setError((e as Error).message);
            // Retain the request ID after an uncertain response, avoiding a second departure.
            if ((e as {status?: number}).status && (e as {status: number}).status < 500) requests.current.delete(key);
        } finally {
            lock.current = false;
            if (alive.current) { setBusy(false); setLoading(false); }
        }
    }

    return <section className="animal-walks" aria-busy={loading || busy}>
        <Toast message={error || message} action={error ? {label: '다시 확인', onClick: () => { setError(''); void refresh(); }} : undefined}/>
        <p className="walk-guide">건강 100%, 포만감 30% 이상이면 출발할 수 있어요. 산책 중에는 농장에서 잠시 자리를 비워요.</p>
        {loading && <p role="status">산책길을 살펴보는 중…</p>}
        {data && <>
            {place ? <ul className="walk-place-list" aria-label="산책 장소">
                {data.places.map(p => <li key={p.id}>
                    <button type="button" className="walk-place-card" aria-pressed={place.id === p.id}
                            disabled={busy} onClick={() => setPlaceId(p.id)}>
                        <strong>{p.name}</strong>
                        <WalkThumbnail place={p} onError={setError}/>
                        {p.description && <span className="walk-place-description">{p.description}</span>}
                        <span className="walk-place-details">
                            <span><span>산책 시간</span><b>{p.durationMinutes}분</b></span>
                            <span><span>포만감</span><b>−{p.fullnessCost}%p</b></span>
                            <span><span>친밀도</span><b>+{p.intimacyGain}%p</b></span>
                            <span><span>완료 경험치</span><b>{p.experienceReward} EXP</b></span>
                            <span><span>장난감 발견 확률</span><b>{p.dropChance}%</b></span>
                        </span>
                    </button>
                </li>)}
            </ul> : <p className="shop-empty">산책할 장소를 준비 중이에요.</p>}
            {!data.animals.length && <p className="shop-empty">함께 산책할 동물이 없어요.</p>}
            <ul className="shelter-animal-list walk-animal-list">{data.animals.map(snapshot => {
                const animal = animalAt(snapshot, now);
                const minutes = animal.walkEndsAt ? Math.max(0, Math.ceil((Date.parse(animal.walkEndsAt) - now) / 60000)) : 0;
                return <AnimalCard key={animal.ownedAnimalId} animal={animal} imageId={animal.ownedAnimalId} owned showDescription={false}>
                    <AnimalStats animal={animal}/>
                    <button type="button" className="secondary" disabled={busy || (!animal.walkEndsAt && (!place || animal.fullness < 30 || animal.health < 100))}
                            title={animal.walkEndsAt ? '누르면 보상 없이 바로 돌아와요.' : undefined}
                            aria-label={animal.walkEndsAt ? `${animal.name} 산책 중 · ${minutes}분 남음 · 보상 없이 돌아오기` : undefined}
                            onClick={() => void (animal.walkEndsAt ? returnEarly(animal) : start(animal))}>
                        {animal.walkEndsAt ? minutes ? `산책 중 · ${minutes}분 남음` : '돌아오는 중…' : '산책 보내기'}
                    </button>
                </AnimalCard>;
            })}</ul>
        </>}
    </section>;
}
