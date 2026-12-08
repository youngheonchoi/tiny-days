import {useEffect, useRef, useState} from 'react';
import type {FormEvent} from 'react';
import {useAnimalCare} from '../api/care';
import AnimalCard from './AnimalCard';
import Toast from './Toast';
import {useBaskets} from '../api/baskets';
import AnimalBaskets from './AnimalBaskets';
import AnimalActions, {AnimalStats} from './AnimalActions';

type OwnedAnimalsProps = {
    hospital?: boolean;
    pendingToy?: string | null;
    onFinishEquip?: () => void;
};

export default function OwnedAnimals(props: OwnedAnimalsProps) {
    const [listVersion, setListVersion] = useState(0);
    return <OwnedAnimalsList key={listVersion} {...props}
        onBasketOpened={() => setListVersion(version => version + 1)}/>;
}

function OwnedAnimalsList({hospital = false, pendingToy, onFinishEquip, onBasketOpened}: OwnedAnimalsProps & {
    onBasketOpened: () => void;
}) {
    const care = useAnimalCare();
    const baskets = useBaskets(!hospital);
    const [equipNotice, setEquipNotice] = useState({text: '', version: 0});
    const equipLock = useRef(false);
    useEffect(() => {
        if (!pendingToy) return;
        const key = (event: KeyboardEvent) => {
            if (event.key === 'Escape') {
                event.preventDefault();
                onFinishEquip?.();
            }
        };
        const cancel = (event: MouseEvent) => {
            event.preventDefault();
            onFinishEquip?.();
        };
        window.addEventListener('keydown', key);
        window.addEventListener('contextmenu', cancel);
        return () => {
            window.removeEventListener('keydown', key);
            window.removeEventListener('contextmenu', cancel);
        };
    }, [pendingToy, onFinishEquip]);

    async function equip(id: string, currentToy: string | null) {
        if (!pendingToy || equipLock.current || care.busy) return;
        if (currentToy === pendingToy) {
            setEquipNotice(previous => ({text: '같은 장난감이에요.', version: previous.version + 1}));
            return;
        }
        setEquipNotice(previous => ({...previous, text: ''}));
        equipLock.current = true;
        try {
            if (await care.act(id, 'toy', pendingToy)) onFinishEquip?.();
        } finally {
            equipLock.current = false;
        }
    }

    const visibleAnimals = hospital ? care.animals.filter(animal => animal.health < 100) : care.animals;
    const [namingId, setNamingId] = useState<string | null>(null);
    const [releaseId, setReleaseId] = useState<string | null>(null);
    const namingAnimal = !hospital && care.animals.find(animal => animal.ownedAnimalId === namingId && animal.canName);
    return <>
        {!hospital && <div className="shelter-refresh">
            <small className="shelter-countdown" aria-label="동물 보유 수 / 최대 보유 수">
                {care.loading ? '…' : care.animals.length + (baskets.state?.baskets.length ?? 0)} / {care.capacity ?? '…'}
            </small>
        </div>}
        <section className={`owned-animals${hospital ? ' hospital-animals' : ''}`}>
            {!hospital && baskets.error && <p role="alert">{baskets.error} <button className="text-button" onClick={() => void baskets.refresh()}>다시 확인</button></p>}
            {care.loading && <p role="status">동물을 불러오는 중…</p>}
            {!hospital && care.error && !namingAnimal && !releaseId && <div role="alert"><p>{care.error}</p>
                <button className="secondary" onClick={() => void care.refresh()}>다시 불러오기</button>
            </div>}
            <Toast key={equipNotice.version}
                   message={hospital ? care.error || care.message : equipNotice.text || care.message}/>
            {!hospital && pendingToy &&
                    <p className="toy-equip-notice" role="status">장착할 동물의 장난감 칸을 눌러주세요. Esc / 우클릭으로 취소 <button
                            type="button" onClick={onFinishEquip}>취소</button></p>}

            {!care.loading && !care.error && visibleAnimals.length === 0 && (hospital || !baskets.state?.baskets.length) && <div className="owned-animals-empty">
                <p>{hospital ? '아픈 동물이 없어요.' : '아직 보유한 동물이 없어요.'}</p></div>}
            <ul className="shelter-animal-list">
                {!hospital && <AnimalBaskets baskets={baskets} onOpened={onBasketOpened}/>}
                {visibleAnimals.map(animal => <AnimalCard
                    key={animal.ownedAnimalId + ':' + animal.id} animal={animal} imageId={animal.ownedAnimalId} owned
                    showDetails showDescription={!hospital}
                    previewAction={!hospital && !animal.evolved && <>
                        <button className="animal-grow" type="button" aria-label={animal.name + ' 성장하기'}
                                title={animal.canGrow ? '성장하기' : '성장 조건을 충족하면 사용할 수 있어요'}
                                disabled={care.busy || care.loading || !animal.canGrow}
                                onClick={() => void care.act(animal.ownedAnimalId, 'grow')}>
                            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                                 strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                                <path d="M12 19V5m-6 6 6-6 6 6"/>
                            </svg>
                        </button>
                    </>}
                    cornerAction={!hospital && <button className="animal-release" type="button" title="보호소로 보내기"
                                                       aria-label={`${animal.name} 보호소로 보내기`} disabled={care.busy}
                                                       onClick={() => setReleaseId(animal.ownedAnimalId)}>
                        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                             strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                            <path d="M9 4H4v16h5M12 12h9m-4-4 4 4-4 4"/>
                        </svg>
                    </button>}
                    nameAction={!hospital && animal.canName &&
                            <button className="animal-name-edit" type="button" aria-label={`${animal.name} 이름 짓기`}
                                    title="이름 짓기" disabled={care.busy || care.loading}
                                    onClick={() => setNamingId(animal.ownedAnimalId)}>
                                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                                     strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                                    <path d="m16 4 4 4M4 20l4.5-1 12-12a2.8 2.8 0 0 0-4-4l-12 12L4 20Z"/>
                                </svg>
                            </button>}>
                {!hospital && <AnimalStats animal={animal}/>}<AnimalActions animal={animal} items={care.items}
                                                                            busy={care.busy || care.loading}
                                                                            act={care.act} hospital={hospital}
                                                                            pendingToy={pendingToy}
                                                                            onEquipToy={() => void equip(animal.ownedAnimalId, animal.toyItemId)}/>
            </AnimalCard>)}</ul>
            {namingAnimal &&
                    <AnimalNameDialog key={namingAnimal.ownedAnimalId} currentName={namingAnimal.name} busy={care.busy}
                                      error={care.error}
                                      onClose={() => setNamingId(null)}
                                      onSave={name => care.nameAnimal(namingAnimal.ownedAnimalId, name)}/>}
            {releaseId && <ReleaseDialog busy={care.busy} error={care.error} onClose={() => setReleaseId(null)}
                                         onSave={reason => care.releaseAnimal(releaseId, reason)}/>}
        </section>
    </>;
}

function ReleaseDialog({busy, error, onClose, onSave}: {
    busy: boolean;
    error: string;
    onClose: () => void;
    onSave: (reason: string) => Promise<boolean>
}) {
    const dialog = useRef<HTMLDialogElement>(null);
    const [reason, setReason] = useState('');
    const [submitted, setSubmitted] = useState(false);
    useEffect(() => {
        const element = dialog.current;
        element?.showModal();
        return () => element?.close();
    }, []);

    async function submit(event: FormEvent) {
        event.preventDefault();
        if (busy || !reason.trim()) return;
        setSubmitted(true);
        if (await onSave(reason.trim())) onClose();
    }

    return <dialog ref={dialog} className="auth-dialog" aria-label="보호소로 보내기" onCancel={event => {
        event.preventDefault();
        if (!busy) onClose();
    }}>
        <button className="auth-close text-button" aria-label="닫기" disabled={busy} onClick={onClose}>×</button>
        <section className="auth-content onboarding"><h2>보호소로 보내기</h2>
            <form onSubmit={submit}><label htmlFor="release-reason">보내는 사유 (최대 50자)</label>
                <textarea id="release-reason" className="release-reason" value={reason}
                          onChange={event => setReason(event.target.value)} maxLength={50} required autoFocus
                          disabled={busy}/>
                <small>동물은 내 동물과 농장에서 제외돼요. 관리자 확인 후 공개되면 사유와 함께 보호소에 표시돼요.</small>
                {submitted && error && <p className="auth-error" role="alert">{error}</p>}
                <button className="primary" disabled={busy || !reason.trim()}>{busy ? '보내는 중…' : '보호소로 보내기'}</button>
            </form>
        </section>
    </dialog>;
}

function AnimalNameDialog({currentName, busy, error, onClose, onSave}: {
    currentName: string; busy: boolean; error: string; onClose: () => void; onSave: (name: string) => Promise<boolean>;
}) {
    const dialog = useRef<HTMLDialogElement>(null);
    const [name, setName] = useState('');
    const [submitted, setSubmitted] = useState(false);
    useEffect(() => {
        const element = dialog.current;
        element?.showModal();
        return () => element?.close();
    }, []);

    async function save(event: FormEvent) {
        event.preventDefault();
        if (busy || !name.trim()) return;
        setSubmitted(true);
        if (await onSave(name.trim())) onClose();
    }

    return <dialog ref={dialog} className="auth-dialog" aria-label={`${currentName} 이름 짓기`} onCancel={event => {
        event.preventDefault();
        if (!busy) onClose();
    }}>
        <button className="auth-close text-button" type="button" aria-label="닫기" disabled={busy} onClick={onClose}>×
        </button>
        <section className="auth-content onboarding">
            <h2>동물 이름 짓기</h2>
            <form onSubmit={save}>
                <label className="sr-only" htmlFor="animal-name">동물 이름</label>
                <input id="animal-name" value={name} onChange={event => setName(event.target.value)} maxLength={10}
                       placeholder={currentName} autoComplete="off" required autoFocus disabled={busy}/>
                <small>1~10자까지 입력할 수 있어요. 이름은 한 번만 정할 수 있어요.</small>
                {submitted && error && <p className="auth-error" role="alert">{error}</p>}
                <button className="primary" type="submit"
                        disabled={busy || !name.trim()}>{busy ? '저장 중…' : '이름 저장'}</button>
            </form>
        </section>
    </dialog>;
}
