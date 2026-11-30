import { useEffect, useRef, useState } from 'react';
import { auth } from '../api/auth';
import AnimalCard from './AnimalCard';
import type { Animal } from './AnimalCard';

export default function AnimalShelter({ hasFarm, onRequireFarm, onAdopted }: { hasFarm: boolean; onRequireFarm: () => void; onAdopted: () => void }) {
  const [animals, setAnimals] = useState<Animal[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [retry, setRetry] = useState(0);
  const [adopting, setAdopting] = useState<string | null>(null);
  const adoptingRef = useRef(false);
  const mounted = useRef(false);
  useEffect(() => {
    let disposed = false;
    mounted.current = true;
    setLoading(true); setError('');
    auth<Animal[]>('shelter-animals').then(value => { if (!disposed) setAnimals(value.filter(animal => animal.active)); })
      .catch(error => { if (!disposed) setError((error as Error).message); })
      .finally(() => { if (!disposed) setLoading(false); });
    return () => { disposed = true; mounted.current = false; };
  }, [retry]);
  async function adopt(animal: Animal) {
    if (!hasFarm) { onRequireFarm(); return; }
    if (adoptingRef.current || animal.owned) return;
    adoptingRef.current = true; setAdopting(animal.id); setError('');
    try {
      await auth('adopt-animal', { id: animal.id });
      if (mounted.current) onAdopted();
    } catch (error) { if (mounted.current) setError((error as Error).message); }
    finally { adoptingRef.current = false; if (mounted.current) setAdopting(null); }
  }
  return <section className="animal-shelter">
    <div className="shelter-tabs" role="tablist" aria-label="동물 보호소 분류">
      <button id="shelter-today-tab" role="tab" aria-selected="true" aria-controls="shelter-today-panel">오늘 방문한 동물</button>
      <button role="tab" aria-selected="false" disabled title="다른 사용자가 사정으로 보호를 맡긴 동물들이에요. 추후 이용할 수 있습니다.">
        입양을 기다리는 동물 <span>준비 중</span>
      </button>
    </div>
    <div id="shelter-today-panel" role="tabpanel" aria-labelledby="shelter-today-tab" className="shelter-panel">
      <p>오늘 방문해서 보호 중인 동물을 확인하는 곳이에요.</p>
      {loading && <p className="shelter-placeholder" role="status">동물을 불러오는 중…</p>}
      {error && <div className="shelter-load-error" role="alert"><p>{error}</p><button className="secondary" onClick={() => setRetry(value => value + 1)}>다시 불러오기</button></div>}
      {!loading && !error && animals.length === 0 && <p className="shelter-placeholder">표시할 동물이 없습니다.</p>}
      {!loading && animals.length > 0 && <ul className="shelter-animal-list">{animals.map(animal => <AnimalCard key={animal.id} animal={animal}>
        <button className="shelter-adopt-button" disabled={!!adopting || animal.owned} onClick={() => void adopt(animal)}>{animal.owned ? '데려옴' : adopting === animal.id ? '데려오는 중…' : '데려가기'}</button>
      </AnimalCard>)}</ul>}
    </div>
  </section>;
}
