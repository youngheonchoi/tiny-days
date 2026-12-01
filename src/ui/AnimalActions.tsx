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
  const toys = items.filter(i => i.type === 'TOY' && BigInt(i.quantity) > 0n);
  const [toy, setToy] = useState(animal.toyItemId || '');
  useEffect(() => { setToy(animal.toyItemId || ''); }, [animal.toyItemId]);
  if (hospital) return <button className="primary hospital-action" disabled={busy || animal.health === 100} onClick={() => void act(animal.ownedAnimalId, 'heal')}>{animal.health === 100 ? '건강해요' : '치료하기 · 100포인트'}</button>;
  return <div className="animal-actions">
    <div className="animal-action-row"><select aria-label={`${animal.name}의 장난감`} disabled={busy} value={toy} onChange={e => setToy(e.target.value)}>
      <option value="">장난감 없음 · 기본 +1%</option>{toys.map(i => <option key={i.id} value={i.id}>{i.name} · {i.grade} · +{i.intimacyGain}%</option>)}
      {animal.toyItemId && !toys.some(i => i.id === animal.toyItemId) && <option value={animal.toyItemId}>현재 장난감 · 사용 중지</option>}
    </select><button className="secondary" disabled={busy || toy === (animal.toyItemId || '')} onClick={() => void act(animal.ownedAnimalId, 'toy', toy)}>{toy ? '장착' : '해제'}</button></div>
    {animal.canGrow && <button className="primary animal-grow" disabled={busy} onClick={() => void act(animal.ownedAnimalId, 'grow')}>성장하기</button>}
  </div>;
}
