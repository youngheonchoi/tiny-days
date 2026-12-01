import { useEffect, useState } from 'react';
import { bubbles } from '../api/care';
import type { CareAnimal, CareItem, CareAction } from '../api/care';

export function AnimalStats({ animal }: { animal: CareAnimal }) {
  return <div className="animal-stats">
    {([['포만감', animal.fullness], ['건강', animal.health], ['친밀도', animal.intimacy]] as const).map(([label, value]) =>
      <label key={label}><span>{label} <b>{value}%</b></span><progress aria-label={label} value={value} max="100" /></label>)}
    {animal.bubble && <p className={'animal-need need-' + animal.bubble}>{bubbles[animal.bubble].label}</p>}
  </div>;
}

export default function AnimalActions({ animal, items, busy, act, hospital = false }: {
  animal: CareAnimal; items: CareItem[]; busy: boolean; hospital?: boolean;
  act: (id: string, action: CareAction, itemId?: string) => Promise<boolean>;
}) {
  const foods = items.filter(i => i.type === 'FOOD' && BigInt(i.quantity) > 0n);
  const toys = items.filter(i => i.type === 'TOY' && BigInt(i.quantity) > 0n);
  const [food, setFood] = useState('');
  const [toy, setToy] = useState(animal.toyItemId || '');
  useEffect(() => { setToy(animal.toyItemId || ''); }, [animal.toyItemId]);
  const selectedFood = foods.some(i => i.id === food) ? food : foods[0]?.id || '';
  if (hospital) return <button className="primary" disabled={busy || animal.health === 100} onClick={() => void act(animal.ownedAnimalId, 'heal')}>{animal.health === 100 ? '건강해요' : '치료하기 · 100포인트'}</button>;
  return <div className="animal-actions">
    <div className="animal-action-row"><select aria-label={`${animal.name}에게 줄 먹이`} value={selectedFood} onChange={e => setFood(e.target.value)} disabled={busy || !foods.length}>
      {!foods.length && <option value="">먹이가 없어요 · 상점에서 구입</option>}
      {foods.map(i => <option key={i.id} value={i.id}>{i.name} · {i.quantity}개</option>)}
    </select><button className="secondary" disabled={busy || animal.fullness === 100 || !selectedFood} onClick={() => void act(animal.ownedAnimalId, 'feed', selectedFood)}>밥 주기</button></div>
    <button className="secondary" disabled={busy} onClick={() => void act(animal.ownedAnimalId, 'pet')}>쓰다듬기{animal.bubble === 'PET' && animal.intimacy < 100 ? ` · +${animal.petGain}%` : ''}</button>
    <small>{animal.intimacy === 100 ? '친밀도가 가득 찼어요.' : '하트 말풍선이 있을 때만 친밀도와 보상을 받아요. (60분마다 한 번)'} 돌봄 보상 {animal.carePoints.toLocaleString()}P</small>
    <div className="animal-action-row"><select aria-label={`${animal.name}의 장난감`} disabled={busy} value={toy} onChange={e => setToy(e.target.value)}>
      <option value="">장난감 없음 · 기본 +1%</option>{toys.map(i => <option key={i.id} value={i.id}>{i.name} · {i.grade} · +{i.intimacyGain}%</option>)}
      {animal.toyItemId && !toys.some(i => i.id === animal.toyItemId) && <option value={animal.toyItemId}>현재 장난감 · 사용 중지</option>}
    </select><button className="secondary" disabled={busy || toy === (animal.toyItemId || '')} onClick={() => void act(animal.ownedAnimalId, 'toy', toy)}>{toy ? '장착' : '해제'}</button></div>
    {animal.canGrow && <button className="primary animal-grow" disabled={busy} onClick={() => void act(animal.ownedAnimalId, 'grow')}>성장하기</button>}
  </div>;
}
