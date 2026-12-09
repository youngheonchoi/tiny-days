import ToySlot from './ToySlot';
import type {CareAnimal, CareItem, CareAction} from '../api/care';

export function AnimalStats({animal}: { animal: CareAnimal }) {
    return <div className="animal-stats">
        {([['포만감', animal.fullness], ['건강', animal.health], ['친밀도', animal.intimacy]] as const).map(([label, value]) =>
                <label key={label}><span>{label}</span>
                    <progress aria-label={label} value={value} max="100"/>
                    <b>{value}%</b></label>)}
    </div>;
}

export default function AnimalActions({animal, items, busy, act, hospital = false, pendingToy, onEquipToy}: {
    animal: CareAnimal; items: CareItem[]; busy: boolean; hospital?: boolean;
    pendingToy?: string | null; onEquipToy?: () => void;
    act: (id: string, action: CareAction, itemId?: string) => Promise<boolean>;
}) {
    if (animal.walkEndsAt) return <p className="animal-walk-status">산책 중이에요. 돌아온 뒤 돌볼 수 있어요.</p>;
    if (hospital) return <button className="primary hospital-action" disabled={busy || animal.health === 100}
                                 onClick={() => void act(animal.ownedAnimalId, 'heal')}>{animal.health === 100 ? '건강해요' : <>치료하기<br/><small>100포인트</small></>}</button>;
    return <div className="animal-actions">
        <ToySlot animal={animal} item={items.find(item => item.id === animal.toyItemId)} busy={busy}
                 selecting={!!pendingToy} onEquip={onEquipToy} onUnequip={() => act(animal.ownedAnimalId, 'toy', '')}/>
    </div>;
}
