import {useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import AnimalCard from './AnimalCard';
import ShelterIntakes from './ShelterIntakes';
import Toast from './Toast';
import todayImage from '../assets/shelter-today.png';
import familyImage from '../assets/shelter-family.png';
import type {Animal} from './AnimalCard';
import {nextShelterRefresh} from './ShelterRefreshCountdown';

export default function AnimalShelter({hasFarm, onRequireFarm, onAdopted}: {
    hasFarm: boolean;
    onRequireFarm: () => void;
    onAdopted: () => void
}) {
    const [animals, setAnimals] = useState<Animal[]>([]);
    const [showToday, setShowToday] = useState(false);
    const [showIntakes, setShowIntakes] = useState(false);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState('');
    const [adoptionError, setAdoptionError] = useState('');
    const [retry, setRetry] = useState(0);
    const [adopting, setAdopting] = useState<string | null>(null);
    const adoptingRef = useRef(false);
    const mounted = useRef(false);
    useEffect(() => {
        let timer: number;
        const schedule = () => {
            window.clearTimeout(timer);
            timer = window.setTimeout(refresh, Math.max(1, nextShelterRefresh() - Date.now()));
        };
        const refresh = () => {
            if (!document.hidden) setRetry(value => value + 1);
            schedule();
        };
        schedule();
        window.addEventListener('focus', refresh);
        const onVisible = () => {
            refresh();
        };
        document.addEventListener('visibilitychange', onVisible);
        return () => {
            window.clearTimeout(timer);
            window.removeEventListener('focus', refresh);
            document.removeEventListener('visibilitychange', onVisible);
        };
    }, []);
    useEffect(() => {
        let disposed = false;
        mounted.current = true;
        setLoading(true);
        setError('');
        auth<Animal[]>('shelter-animals').then(value => {
            if (!disposed) setAnimals(value.filter(animal => animal.active));
        })
                .catch(error => {
                    if (!disposed) setError((error as Error).message);
                })
                .finally(() => {
                    if (!disposed) setLoading(false);
                });
        return () => {
            disposed = true;
            mounted.current = false;
        };
    }, [retry]);

    async function adopt(animal: Animal) {
        if (!hasFarm) {
            onRequireFarm();
            return;
        }
        if (adoptingRef.current || animal.owned) return;
        adoptingRef.current = true;
        setAdopting(animal.id);
        setAdoptionError('');
        try {
            await auth('adopt-animal', {id: animal.id});
            if (mounted.current) onAdopted();
        } catch (error) {
            if (mounted.current) setAdoptionError((error as Error).message);
        } finally {
            adoptingRef.current = false;
            if (mounted.current) setAdopting(null);
        }
    }

    if (showIntakes) return <section className="animal-shelter">
        <div className="shelter-list-heading">
            <button className="text-button" onClick={() => setShowIntakes(false)}>← 돌아가기</button>
            <h2>새 가족을 기다리는 동물</h2></div>
        <ShelterIntakes hasFarm={hasFarm} onRequireFarm={onRequireFarm}/>
    </section>;
    if (!showToday) return <section className="shelter-choices" aria-label="동물 보호소 분류">
        <button className="shelter-choice" type="button" onClick={() => setShowToday(true)}>오늘 온 동물<img src={todayImage}
                                                                                                        alt=""/>
        </button>
        <button className="shelter-choice" type="button" onClick={() => setShowIntakes(true)}>새 가족을 기다리는 동물<img
                src={familyImage} alt=""/></button>
    </section>;
    return <section className="animal-shelter">
        <Toast message={adoptionError}/>
        <div className="shelter-list-heading">
            <button className="text-button" type="button" onClick={() => setShowToday(false)}>← 돌아가기</button>
            <h2 id="shelter-today-title">오늘 온 동물</h2>
        </div>
        <div aria-labelledby="shelter-today-title" className="shelter-panel">
            {loading && <p className="shelter-placeholder" role="status">동물을 불러오는 중…</p>}
            {error && <div className="shelter-load-error" role="alert"><p>{error}</p>
                <button className="secondary" onClick={() => setRetry(value => value + 1)}>다시 불러오기</button>
            </div>}
            {!loading && !error && animals.length === 0 && <p className="shelter-placeholder">표시할 동물이 없습니다.</p>}
            {!loading && animals.length > 0 &&
                    <ul className="shelter-animal-list">{animals.map(animal => <AnimalCard key={animal.id}
                                                                                           animal={animal}>
                        <button className="shelter-adopt-button" disabled={!!adopting || animal.owned}
                                onClick={() => void adopt(animal)}>{adopting === animal.id ? '데려오는 중…' : '데려가기'}</button>
                    </AnimalCard>)}</ul>}
        </div>
    </section>;
}
