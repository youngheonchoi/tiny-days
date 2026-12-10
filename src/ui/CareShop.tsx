import {useEffect, useState} from 'react';
import {useAnimalCare} from '../api/care';
import type {CareItem} from '../api/care';
import {auth} from '../api/auth';
import DecorationSprite from '../game/DecorationSprite';
import Toast from './Toast';
import type {FloorTile} from '../game/FarmFloor';

const categories: { type: CareItem['type']; name: string }[] = [
    {type: 'STRUCTURE', name: '장식'}, {type: 'MAP_TILE', name: '바닥'},
];
const categoryName = (type: CareItem['type']) => categories.find(category => category.type === type)!.name;

function ItemImage({item}: { item: CareItem }) {
    const [sprite, setSprite] = useState<FloorTile | null>(null);
    useEffect(() => {
        let disposed = false;
        setSprite(null);
        if (item.hasImage) auth<FloorTile>('care-item-image', {id: item.id}).then(value => {
            if (!disposed) setSprite(value);
        }).catch(() => {
        });
        return () => {
            disposed = true;
        };
    }, [item.id, item.hasImage]);
    if (sprite?.imageDataUrl && sprite.frameWidth && sprite.frameHeight) {
        const scale = Math.min(64 / sprite.frameWidth, 64 / sprite.frameHeight, 3);
        return <span role="img" aria-label={item.name} style={{
            display: 'block',
            width: sprite.frameWidth * scale,
            height: sprite.frameHeight * scale
        }}><DecorationSprite sprite={sprite}/></span>;
    }
    return <span className="care-item-placeholder" aria-hidden="true">{categoryName(item.type)}</span>;
}

export default function CareShop() {
    const care = useAnimalCare(true, {loadAnimals: false});
    const [category, setCategory] = useState<CareItem['type']>('STRUCTURE');
    const visibleItems = care.items.filter(item => item.type === category);
    return <section className="care-shop">
        <div className="inventory-categories" role="group" aria-label="상품 종류">
            {categories.map(item => <button key={item.type} className="secondary" type="button"
                                            aria-pressed={category === item.type}
                                            onClick={() => setCategory(item.type)}>{item.name}</button>)}
        </div>
        {care.loading && <p role="status">상점을 불러오는 중…</p>}
        <Toast message={care.error || care.message}/>
        {!care.loading && !care.error && !visibleItems.length &&
                <p className="shop-empty">아직 등록된 {categoryName(category)} 상품이 없어요.</p>}
        <ul className="care-shop-list">{visibleItems.map(item => {
            const description = (item.description ?? '').trim();
            const hasTooltip = item.type === 'TOY' || Boolean(description);
            return <li key={item.id}>
            <div className="shop-item-image" tabIndex={hasTooltip ? 0 : undefined} aria-label={hasTooltip ? `${item.name} 설명` : undefined}
                 aria-describedby={hasTooltip ? `shop-description-${item.id}` : undefined}>
                <ItemImage item={item}/>
                {hasTooltip && <div className="shop-item-tooltip" id={`shop-description-${item.id}`} role="tooltip">
                    {item.type === 'TOY' ? <>
                        <strong className="toy-grade-name" data-toy-grade={item.grade}>{item.name}</strong>
                        <p>쓰다듬기 친밀도 +{item.intimacyGain}%</p>
                    </> : <p>{description}</p>}
                </div>}
            </div>
            <h2 className="toy-grade-name"
                data-toy-grade={item.type === 'TOY' ? item.grade : undefined}>{item.name}</h2>
            <button className="primary"
                    disabled={care.busy || care.loading || (item.type === 'MAP_TILE' && BigInt(item.quantity) > 0n)}
                    onClick={() => void care.buy(item.id)}>{item.type === 'MAP_TILE' && BigInt(item.quantity) > 0n ? '보유중' : item.price === '0' ? '무료' : BigInt(item.price).toLocaleString() + 'P · 구입'}</button>
        </li>;
        })}</ul>
    </section>;
}
