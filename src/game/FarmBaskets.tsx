import Toast from '../ui/Toast';
import {useEffect, useState} from 'react';
import basketImage from '../assets/animal-basket.png';
import {useBaskets} from '../api/baskets';

export default function FarmBaskets({floorHeight, onDrop}: {floorHeight: number; onDrop?: (visible: boolean) => void}) {
    const baskets = useBaskets();
    useEffect(() => { onDrop?.(Boolean(baskets.drop)); }, [baskets.drop, onDrop]);
    const [notice, setNotice] = useState('');
    useEffect(() => {
        if (!notice) return;
        const timer = window.setTimeout(() => setNotice(''), 4000);
        return () => clearTimeout(timer);
    }, [notice]);
    return <>
        <div className="farm-gifts" style={{bottom: floorHeight}}>
            {baskets.drop && <button type="button" className="farm-gift" data-farm-control
                style={{left: '50%'}} aria-label="동물 바구니 받기" title="동물 바구니 받기 · 내 동물칸에 보관해요"
                disabled={baskets.busy}
                onPointerEnter={() => window.desktop?.setClickThrough(false)}
                onPointerLeave={() => window.desktop?.setClickThrough(true)}
                onFocus={() => window.desktop?.setClickThrough(false)}
                onBlur={() => window.desktop?.setClickThrough(true)}
                onClick={async () => { if (baskets.drop && await baskets.act('basket-collect', baskets.drop)) setNotice('바구니를 받았어요! 내 동물에서 확인해주세요.'); }}>
                <img src={basketImage} width="30" height="30" alt="" draggable={false}/>
            </button>}
        </div>
        <Toast message={baskets.error || notice}/>
    </>;
}
