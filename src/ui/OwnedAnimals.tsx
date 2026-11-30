import { useEffect, useState } from 'react';
import { auth } from '../api/auth';
import AnimalCard from './AnimalCard';
import type { Animal } from './AnimalCard';

type OwnedAnimal = Animal & { ownedAnimalId: string; growthStage: number };

export default function OwnedAnimals({ onShelter }: { onShelter: () => void }) {
  const [animals, setAnimals] = useState<OwnedAnimal[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [retry, setRetry] = useState(0);
  useEffect(() => {
    let disposed = false;
    setLoading(true); setError('');
    auth<OwnedAnimal[]>('owned-animals').then(value => { if (!disposed) setAnimals(value); })
      .catch(error => { if (!disposed) setError((error as Error).message); })
      .finally(() => { if (!disposed) setLoading(false); });
    return () => { disposed = true; };
  }, [retry]);
  return <section className="owned-animals">
    {loading && <p role="status">동물을 불러오는 중…</p>}
    {error && <div role="alert"><p>{error}</p><button className="secondary" onClick={() => setRetry(value => value + 1)}>다시 불러오기</button></div>}
    {!loading && !error && animals.length === 0 && <div className="owned-animals-empty"><p>아직 보유한 동물이 없어요.</p><button className="secondary" onClick={onShelter}>동물 보호소 가기</button></div>}
    {!loading && !error && animals.length > 0 && <ul className="shelter-animal-list">{animals.map(animal => <AnimalCard key={animal.ownedAnimalId} animal={animal} imageId={animal.ownedAnimalId} owned />)}</ul>}
  </section>;
}
