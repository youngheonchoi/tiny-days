import Toast from './Toast';
import {bubbles, useAnimalCare} from '../api/care';
import type {CareAnimal} from '../api/care';

export default function AnimalStatusSummary({hasFarm}: { hasFarm: boolean }) {
    return hasFarm ? <LiveSummary/> : <Summary animals={[]}/>;
}

function LiveSummary() {
    const care = useAnimalCare(false);
    return <Summary animals={care.animals.filter(a => !a.walkEndsAt)} loading={care.loading} error={care.error}/>;
}

function Summary({animals, loading = false, error = ''}: { animals: CareAnimal[]; loading?: boolean; error?: string }) {
    const stats = [
        {key: 'HUNGER' as const, label: '배고픈 동물', count: animals.filter(a => a.fullness < 100).length},
        {key: 'HEALTH' as const, label: '아픈 동물', count: animals.filter(a => a.health < 100).length},
        {key: 'PET' as const, label: '쓰다듬기 요청', count: animals.filter(a => a.bubble === 'PET').length},
        {key: 'GROW' as const, label: '성장 가능한 동물', count: animals.filter(a => a.canGrow).length},
    ];
    return <section className="dashboard-animal-summary" aria-label="동물 상태 요약" aria-busy={loading}>
        <h2 className="dashboard-summary-title">알림</h2>
        <dl>{stats.map(stat => <div key={stat.key} title={stat.label}>
            <dt><span className="sr-only">{stat.label}</span>
                <svg viewBox={bubbles[stat.key].viewBox} aria-hidden="true">
                    <image href={bubbles[stat.key].image} width={bubbles[stat.key].width}
                           height={bubbles[stat.key].height}/>
                </svg>
            </dt>
            <dd>{loading ? '…' : error ? '—' : stat.count}</dd>
        </div>)}</dl>
        <Toast message={error ? '동물 상태를 불러오지 못했어요.' : ''}/>
    </section>;
}
