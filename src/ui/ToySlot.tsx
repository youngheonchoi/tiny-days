import {useEffect, useRef, useState} from 'react';
import {createPortal} from 'react-dom';
import {auth} from '../api/auth';
import type {CareAnimal, CareItem} from '../api/care';
import type {FloorTile} from '../game/FarmFloor';
import DecorationSprite from '../game/DecorationSprite';

export default function ToySlot({animal, item, busy, selecting, onEquip, onUnequip}: {
    animal: CareAnimal; item?: CareItem; busy: boolean; selecting: boolean;
    onEquip?: () => void; onUnequip: () => Promise<boolean>;
}) {
    const root = useRef<HTMLDivElement>(null);
    const button = useRef<HTMLButtonElement>(null);
    const [sprite, setSprite] = useState<FloorTile | null>(null);
    const [hover, setHover] = useState(false);
    const [open, setOpen] = useState(false);
    useEffect(() => {
        setSprite(null);
        setOpen(false);
        setHover(false);
        let disposed = false;
        if (item?.hasImage) auth<FloorTile>('care-item-image', {id: item.id}).then(value => {
            if (!disposed) setSprite({...value, frameCount: 1});
        }).catch(() => {
        });
        return () => {
            disposed = true;
        };
    }, [item?.id, item?.hasImage]);
    useEffect(() => {
        if (selecting) {
            setOpen(false);
            setHover(false);
        }
    }, [selecting]);
    useEffect(() => {
        const dismiss = (event: PointerEvent) => {
            if (!root.current?.contains(event.target as Node)) setOpen(false);
        };
        const key = (event: KeyboardEvent) => {
            if (event.key === 'Escape') {
                setOpen(false);
                setHover(false);
            }
        };
        const hide = () => setHover(false);
        document.addEventListener('pointerdown', dismiss);
        document.addEventListener('keydown', key);
        window.addEventListener('scroll', hide, true);
        window.addEventListener('resize', hide);
        return () => {
            document.removeEventListener('pointerdown', dismiss);
            document.removeEventListener('keydown', key);
            window.removeEventListener('scroll', hide, true);
            window.removeEventListener('resize', hide);
        };
    }, []);
    const rect = button.current?.getBoundingClientRect();
    const width = Math.min(260, window.innerWidth - 24);
    const scale = sprite ? Math.min(24 / (sprite.frameWidth || 32), 24 / (sprite.frameHeight || 32)) : 1;
    return <div ref={root} className={'animal-toy-slot' + (selecting ? ' is-selecting' : '')}>
        <button ref={button} type="button" data-toy-grade={item?.grade} className="inventory-slot" disabled={busy}
                aria-label={`${animal.name}의 장난감: ${item?.name || (animal.toyItemId ? '장착된 장난감' : '없음')}${selecting ? ' · 여기에 장착' : ''}`}
                aria-expanded={selecting ? undefined : open}
                aria-describedby={hover && item && !open ? `toy-${animal.ownedAnimalId}` : undefined}
                onMouseEnter={() => setHover(true)} onMouseLeave={() => setHover(false)}
                onFocus={() => setHover(true)} onBlur={() => setHover(false)}
                onClick={() => {
                    setHover(false);
                    if (selecting) onEquip?.(); else if (animal.toyItemId) setOpen(value => !value);
                }}>
            {sprite?.imageDataUrl ? <span style={{
                        width: (sprite.frameWidth || 32) * scale,
                        height: (sprite.frameHeight || 32) * scale
                    }}><DecorationSprite sprite={sprite}/></span>
                    : animal.toyItemId ?
                            <svg viewBox="0 0 32 32" width="22" height="22" fill="none" stroke="currentColor"
                                 strokeWidth="2" aria-hidden="true">
                                <circle cx="16" cy="16" r="12"/>
                                <path d="M6 7c10 1 8 16 20 18M25 6C15 8 17 23 7 26"/>
                            </svg> : null}
        </button>
        {!selecting && open && animal.toyItemId && <button className="toy-unequip" type="button" disabled={busy}
                                                           onClick={async () => {
                                                               if (await onUnequip()) setOpen(false);
                                                           }}>장착해제</button>}
        {hover && item && !open && !selecting && rect && createPortal(<div id={`toy-${animal.ownedAnimalId}`}
                                                                           className="inventory-tooltip" role="tooltip"
                                                                           style={{
                                                                               width,
                                                                               left: Math.max(12, Math.min(window.innerWidth - width - 12, rect.right + 12)),
                                                                               top: Math.max(12, Math.min(rect.top, window.innerHeight - 200))
                                                                           }}>
            <h3 className="toy-grade-name" data-toy-grade={item.grade}>{item.name}</h3>
            <p className="inventory-item-description">{item.description || '-'}</p>
            <dl className="inventory-item-stats">
                <div>
                    <dt>등급</dt>
                    <dd>{item.grade}</dd>
                </div>
                <div>
                    <dt>쓰다듬기 친밀도</dt>
                    <dd>+{item.intimacyGain}%</dd>
                </div>
            </dl>
        </div>, document.body)}
    </div>;
}
