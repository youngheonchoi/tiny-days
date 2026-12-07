import {useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import {useAnimalCare} from '../api/care';
import FarmAnimalSprite from './FarmAnimalSprite';
import type {AnimalSprite} from './FarmAnimalSprite';
import {FarmDroppedFood, FarmFeedControls, useFarmFeeding} from './FarmFeeding';

export default function FarmAnimals({floorHeight, controlHost}: {
    floorHeight: number;
    controlHost: HTMLDivElement | null
}) {
    const care = useAnimalCare(false);
    const host = useRef<HTMLDivElement>(null);
    const [sprites, setSprites] = useState<Record<string, AnimalSprite>>({});
    const [imageError, setImageError] = useState('');
    const [size, setSize] = useState({width: 0, height: 0});
    const [feeds, setFeeds] = useState<Record<string, number>>({});
    const previousFullness = useRef(new Map<string, number>());
    const positions = useRef(new Map<string, number>());
    const feeding = useFarmFeeding({
        animals: care.animals, width: size.width, positions,
        onEaten: (id, result) => {
            previousFullness.current.set(id, 100);
            care.receive(result);
            setFeeds(previous => ({...previous, [id]: (previous[id] || 0) + 1}));
        }
    });
    useEffect(() => {
        const fed = care.animals.filter(a => a.fullness === 100 && (previousFullness.current.get(a.ownedAnimalId) ?? 100) < 100);
        previousFullness.current = new Map(care.animals.map(a => [a.ownedAnimalId, a.fullness]));
        if (fed.length) setFeeds(previous => {
            const next = {...previous};
            for (const animal of fed) next[animal.ownedAnimalId] = (next[animal.ownedAnimalId] || 0) + 1;
            return next;
        });
    }, [care.animals]);
    const signature = care.animals.map(a => a.ownedAnimalId + ':' + a.id + ':' + a.hasImage).join(',');
    const latestAnimals = useRef(care.animals);
    latestAnimals.current = care.animals;
    useEffect(() => {
        if (!host.current) return;
        const observer = new ResizeObserver(([entry]) => setSize({
            width: entry.contentRect.width,
            height: entry.contentRect.height
        }));
        observer.observe(host.current);
        return () => observer.disconnect();
    }, []);
    useEffect(() => {
        let disposed = false;

        async function refresh() {
            const animals = latestAnimals.current;
            const results = await Promise.allSettled(animals.filter(a => a.hasImage).map(async animal => {
                const sprite = await auth<AnimalSprite>('owned-animal-image', {id: animal.ownedAnimalId});
                if (!sprite.imageDataUrl || !sprite.frameWidth || !sprite.frameHeight) throw new Error('Missing animal image');
                return {key: animal.ownedAnimalId + ':' + animal.id, sprite};
            }));
            if (disposed) return;
            setSprites(previous => {
                const next: Record<string, AnimalSprite> = {};
                for (const animal of animals) {
                    const key = animal.ownedAnimalId + ':' + animal.id;
                    const loaded = results.flatMap(r => r.status === 'fulfilled' && r.value.key === key ? [r.value.sprite] : [])[0];
                    if (loaded) next[key] = JSON.stringify(loaded) === JSON.stringify(previous[key]) ? previous[key] : loaded;
                    else if (previous[key]) next[key] = previous[key];
                }
                return next;
            });
            setImageError(results.some(r => r.status === 'rejected') ? '일부 동물 이미지를 불러오지 못했어요. 농장을 다시 열어주세요.' : '');
        }

        void refresh();
        const onVisible = () => {
            if (!document.hidden) void refresh();
        };
        document.addEventListener('visibilitychange', onVisible);
        return () => {
            disposed = true;
            document.removeEventListener('visibilitychange', onVisible);
        };
    }, [signature]);
    const visible = care.animals.filter(a => sprites[a.ownedAnimalId + ':' + a.id]);
    return <>
        <div ref={host} className="farm-animals" style={{bottom: floorHeight}} aria-label="농장의 보유 동물">
            {visible.map((a, index) => {
                const sprite = sprites[a.ownedAnimalId + ':' + a.id];
                const fw = sprite.frameWidth!, fh = sprite.frameHeight!;
                const scale = Math.min(1, 64 / fw, Math.max(1, Math.min(72, size.height - 36)) / fh, size.width / Math.max(1, visible.length) / fw);
                return <FarmAnimalSprite key={a.ownedAnimalId + ':' + a.id} name={a.name} sprite={sprite}
                                         width={fw * scale} height={fh * scale} areaWidth={size.width}
                                         initialPosition={(index + 0.5) / visible.length}
                                         bubble={a.bubble} onPet={() => {
                    void care.act(a.ownedAnimalId, 'pet');
                }} feedVersion={feeds[a.ownedAnimalId] || 0}
                                         foodTarget={feeding.targets[a.ownedAnimalId]}
                                         onFoodReached={id => feeding.reach(a.ownedAnimalId, id)}
                                         onPosition={x => positions.current.set(a.ownedAnimalId, x)}/>;
            })}
        </div>
        <FarmDroppedFood drops={feeding.drops} floorHeight={floorHeight}/>
        <FarmFeedControls controlHost={controlHost} feeding={feeding} floorHeight={floorHeight}/>
        {(care.error || imageError) &&
                <div className="farm-animal-error" role="status">{care.error || imageError}</div>}
    </>;
}
