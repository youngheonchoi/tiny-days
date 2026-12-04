import {useEffect, useState} from 'react';
import {auth} from '../api/auth';
import AnimalCard from './AnimalCard';
import type {Animal} from './AnimalCard';

type CollectionGroup = { id: string; name: string; animals: (Animal & { discovered: boolean })[] };

export default function AnimalCollection() {
    const [groups, setGroups] = useState<CollectionGroup[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState('');
    const [retry, setRetry] = useState(0);
    useEffect(() => {
        let disposed = false;
        let running = false;

        async function refresh() {
            if (running) return;
            running = true;
            try {
                const result = await auth<CollectionGroup[]>('animal-collection');
                if (!disposed) {
                    setGroups(result);
                    setError('');
                }
            } catch (error) {
                if (!disposed) setError((error as Error).message);
            } finally {
                running = false;
                if (!disposed) setLoading(false);
            }
        }

        const update = () => {
            if (!document.hidden) void refresh();
        };
        void refresh();
        window.addEventListener('focus', update);
        window.addEventListener('care-changed', update);
        document.addEventListener('visibilitychange', update);
        const unsubscribe = window.desktop?.onAnimalsChanged(update);
        const timer = window.setInterval(update, 30000);
        return () => {
            disposed = true;
            window.removeEventListener('focus', update);
            window.removeEventListener('care-changed', update);
            document.removeEventListener('visibilitychange', update);
            unsubscribe?.();
            window.clearInterval(timer);
        };
    }, [retry]);

    return <section className="animal-collection">
        {loading && <p role="status">도감을 불러오는 중…</p>}
        {error && <div role="alert"><p>{error}</p>
            <button className="secondary" onClick={() => setRetry(value => value + 1)}>다시 불러오기</button>
        </div>}
        {groups.map(group => <section className="collection-group" key={group.id} aria-label={group.name}>
            <h2>{group.name}</h2>
            <ul className="shelter-animal-list">{group.animals.map(animal =>
                    <AnimalCard key={animal.id} animal={animal} collection silhouette={!animal.discovered}/>
            )}</ul>
        </section>)}
    </section>;
}
