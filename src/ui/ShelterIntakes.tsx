import {useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import AnimalCard from './AnimalCard';
import type {Animal} from './AnimalCard';
import {nextShelterRefresh} from './ShelterRefreshCountdown';
import Toast from './Toast';

type Intake = Animal & { intakeId: string; reason: string; adopted: boolean };
type State = { entries: Intake[]; canAdopt: boolean; visitDate: string };
export default function ShelterIntakes({hasFarm, onRequireFarm}: { hasFarm: boolean; onRequireFarm: () => void }) {
    const [state, setState] = useState<State>({entries: [], canAdopt: false, visitDate: ''});
    const [retry, setRetry] = useState(0);
    const [loading, setLoading] = useState(true);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [loadError, setLoadError] = useState('');
    const [message, setMessage] = useState('');
    const mounted = useRef(false), mutating = useRef(false), generation = useRef(0);
    useEffect(() => {
        mounted.current = true;
        return () => {
            mounted.current = false;
            generation.current++;
        };
    }, []);
    useEffect(() => {
        if (mutating.current) return;
        const current = ++generation.current;
        setLoading(true);
        auth<State>('shelter-intake-state').then(result => {
            if (mounted.current && current === generation.current) {
                setState(result);
                setLoadError('');
            }
        })
                .catch(e => {
                    if (mounted.current && current === generation.current) setLoadError((e as Error).message);
                })
                .finally(() => {
                    if (mounted.current && current === generation.current) setLoading(false);
                });
    }, [retry]);
    useEffect(() => {
        const refresh = () => {
            if (!mutating.current) setRetry(value => value + 1);
        };
        window.addEventListener('focus', refresh);
        const timer = window.setInterval(refresh, 30000);
        const cycleTimer = window.setTimeout(refresh, nextShelterRefresh() - Date.now() + 50);
        return () => {
            window.removeEventListener('focus', refresh);
            clearInterval(timer);
            clearTimeout(cycleTimer);
        };
    }, [state.visitDate]);

    async function adopt(entry: Intake) {
        if (!hasFarm) {
            onRequireFarm();
            return;
        }
        if (mutating.current || loading || !state.canAdopt || entry.adopted) return;
        mutating.current = true;
        generation.current++;
        setBusy(true);
        setError('');
        setMessage('');
        try {
            const result = await auth<State>('adopt-shelter-intake', {id: entry.intakeId});
            if (mounted.current) {
                setState(result);
                setMessage('새 가족을 데려왔어요.');
            }
            window.dispatchEvent(new Event('care-changed'));
        } catch (e) {
            if (mounted.current) setError((e as Error).message);
        } finally {
            mutating.current = false;
            if (mounted.current) {
                setBusy(false);
                setLoading(false);
                setRetry(value => value + 1);
            }
        }
    }

    return <div className="shelter-panel">
        {loading && !state.entries.length && <p role="status">동물을 불러오는 중…</p>}
        <Toast message={error || loadError || message}/>
        {!loading && !loadError && state.entries.length === 0 &&
                <p className="shelter-placeholder">새 가족을 기다리는 동물이 없어요.</p>}
        <ul className="shelter-animal-list">{state.entries.map(entry => <AnimalCard key={entry.intakeId}
                                                                                    animal={{...entry, description: ''}}
                                                                                    collection showDetails={false}>
            <h3>{entry.name}</h3><p className="intake-reason">{entry.reason}</p>
            <button type="button" className="shelter-adopt-button"
                    disabled={loading || busy || entry.adopted || (hasFarm && !state.canAdopt)}
                    onClick={() => void adopt(entry)}>데려가기
            </button>
        </AnimalCard>)}</ul>
    </div>;
}
