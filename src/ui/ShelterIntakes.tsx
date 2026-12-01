import { useEffect, useState } from 'react';
import { auth } from '../api/auth';
import AnimalCard from './AnimalCard';
import type { Animal } from './AnimalCard';
import { nextShelterRefresh } from './ShelterRefreshCountdown';

type Intake = Animal & { intakeId: string; reason: string };
export default function ShelterIntakes() {
  const [entries, setEntries] = useState<Intake[]>([]);
  const [retry, setRetry] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  useEffect(() => {
    let disposed = false;
    setLoading(true); setError('');
    auth<Intake[]>('shelter-intakes').then(result => { if (!disposed) setEntries(result); })
      .catch(error => { if (!disposed) setError((error as Error).message); })
      .finally(() => { if (!disposed) setLoading(false); });
    const refresh = () => setRetry(value => value + 1);
    window.addEventListener('focus', refresh);
    const timer = window.setInterval(refresh, 30000);
    const cycleTimer = window.setTimeout(refresh, nextShelterRefresh() - Date.now() + 50);
    return () => { disposed = true; window.removeEventListener('focus', refresh); window.clearInterval(timer); window.clearTimeout(cycleTimer); };
  }, [retry]);
  return <div className="shelter-panel">
    {loading && <p role="status">동물을 불러오는 중…</p>}
    {error && <p role="alert">{error}<button className="text-button" onClick={() => setRetry(value => value + 1)}>다시 불러오기</button></p>}
    {!loading && !error && entries.length === 0 && <p className="shelter-placeholder">새 가족을 기다리는 동물이 없어요.</p>}
    {!loading && !error && <ul className="shelter-animal-list">{entries.map(entry => <AnimalCard key={entry.intakeId} animal={{ ...entry, description: '' }} collection showDetails={false}>
      <h3>{entry.name}</h3><p className="intake-reason">{entry.reason}</p>
    </AnimalCard>)}</ul>}
  </div>;
}
