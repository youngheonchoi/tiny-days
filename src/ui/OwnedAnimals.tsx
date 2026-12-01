import { useAnimalCare } from '../api/care';
import AnimalCard from './AnimalCard';
import AnimalActions, { AnimalStats } from './AnimalActions';

export default function OwnedAnimals({ onShelter, hospital = false }: { onShelter: () => void; hospital?: boolean }) {
  const care = useAnimalCare();
  return <section className="owned-animals">
    {hospital && <p>아픈 동물을 치료해요. 한 마리당 100포인트로 건강을 100% 회복합니다.</p>}
    {care.loading && <p role="status">동물을 불러오는 중…</p>}
    {care.error && <div role="alert"><p>{care.error}</p><button className="secondary" onClick={() => void care.refresh()}>다시 불러오기</button></div>}
    {care.message && <p className="care-message" role="status">{care.message}</p>}
    {!care.loading && !care.error && care.animals.length === 0 && <div className="owned-animals-empty"><p>아직 보유한 동물이 없어요.</p><button className="secondary" onClick={onShelter}>동물 보호소 가기</button></div>}
    <ul className="shelter-animal-list">{care.animals.map(animal => <AnimalCard key={animal.ownedAnimalId + ':' + animal.id} animal={animal} imageId={animal.ownedAnimalId} owned>
      <AnimalStats animal={animal} /><AnimalActions animal={animal} items={care.items} busy={care.busy || care.loading} act={care.act} hospital={hospital} />
    </AnimalCard>)}</ul>
  </section>;
}
