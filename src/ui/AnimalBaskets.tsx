import type {useBaskets} from '../api/baskets';
import {BASKET_WINDOW} from '../game/basket-clock';
import basketImage from '../assets/animal-basket.png';

export default function AnimalBaskets({baskets, onOpened}: {
    baskets: ReturnType<typeof useBaskets>;
    onOpened: () => void;
}) {
    return <>{baskets.state?.baskets.map(basket => {
        const remaining = Math.max(0, Date.parse(basket.readyAt) - baskets.now);
        const ready = remaining === 0;
        const progress = Math.max(0, Math.min(100, (1 - remaining / BASKET_WINDOW) * 100));
        const minutes = Math.ceil(remaining / 60_000);
        const hours = Math.floor(minutes / 60);
        const timeLeft = ready ? '준비 완료' : hours ? hours + '시간 ' + minutes % 60 + '분' : minutes + '분';
        return <li className="shelter-animal-card basket-card" key={basket.id}>
            <div className="animal-preview-area">
                <div className="shelter-animal-preview">
                    <img src={basketImage} width="90" height="90" alt="동물 바구니"/>
                </div>
            </div>
            <div className="animal-card-title"><h3>수줍은 새 친구</h3></div>
            <div className="animal-stats basket-progress">
                <label title={ready ? '새 친구가 나올 준비를 마쳤어요.' : timeLeft + ' 뒤에 나올 수 있어요.'}>
                    <span>기다림</span>
                    <progress aria-label="바구니 대기 시간 진행도" aria-valuetext={ready ? timeLeft : timeLeft + ' 남음'} value={progress} max="100"/>
                    <b>{Math.floor(progress)}%</b>
                </label>
            </div>
            <p className="shelter-animal-description">아직 바구니 안에서 마음을 열고 있어요.</p>
            {ready && <button className="secondary" disabled={baskets.busy}
                onClick={async () => { if (await baskets.act('basket-open', basket.id)) onOpened(); }}>나와 볼래?</button>}
        </li>;
    })}</>;
}
