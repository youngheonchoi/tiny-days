import {useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import giftImage from '../assets/gift.png';

type GiftState = {
    giftId: string | null;
    position: number | null;
    reward: number;
    remaining: number;
    points: string;
    collected: boolean;
    expiresAt: string | null;
    serverTime: string;
    expiresOnClient?: number
};
const received = (value: GiftState): GiftState => ({
    ...value,
    expiresOnClient: value.expiresAt ? Date.now() + Math.max(0, Date.parse(value.expiresAt) - Date.parse(value.serverTime)) : undefined
});

export default function FarmGifts({floorHeight}: { floorHeight: number }) {
    const [gift, setGift] = useState<GiftState | null>(null);
    const [notice, setNotice] = useState('');
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const alive = useRef(false);
    const generation = useRef(0);
    useEffect(() => {
        alive.current = true;
        let visiting = false;

        async function visit() {
            if (document.hidden || visiting || lock.current) return;
            visiting = true;
            const current = ++generation.current;
            try {
                const value = await auth<GiftState>('gift-visit');
                if (alive.current && current === generation.current) setGift(received(value));
            } catch { /* Keep an unclaimed gift and retry on the next visit. */
            } finally {
                visiting = false;
            }
        }

        void visit();
        const timer = window.setInterval(() => {
            void visit();
        }, 30000);
        const visible = () => {
            void visit();
        };
        document.addEventListener('visibilitychange', visible);
        return () => {
            alive.current = false;
            generation.current++;
            clearInterval(timer);
            document.removeEventListener('visibilitychange', visible);
        };
    }, []);
    useEffect(() => {
        if (!gift?.giftId || gift.expiresOnClient === undefined) return;
        const id = gift.giftId;
        const timer = window.setTimeout(() => {
            setGift(previous => previous?.giftId === id ? {...previous, giftId: null, expiresAt: null} : previous);
        }, Math.max(0, gift.expiresOnClient - Date.now()));
        return () => clearTimeout(timer);
    }, [gift?.giftId, gift?.expiresOnClient]);
    useEffect(() => {
        if (!notice) return;
        const timer = window.setTimeout(() => setNotice(''), 4000);
        return () => clearTimeout(timer);
    }, [notice]);

    async function collect() {
        if (!gift?.giftId || lock.current || (gift.expiresOnClient !== undefined && Date.now() >= gift.expiresOnClient)) return;
        lock.current = true;
        generation.current++;
        setBusy(true);
        setNotice('');
        try {
            const value = await auth<GiftState>('gift-collect', {id: gift.giftId});
            if (alive.current) {
                setGift(received(value));
                setNotice(value.collected ? `선물을 주웠어요! +${gift.reward}P` : '이미 받은 선물이에요.');
            }
            window.dispatchEvent(new Event('care-changed'));
        } catch (e) {
            if (alive.current) setNotice((e as Error).message);
        } finally {
            lock.current = false;
            if (alive.current) setBusy(false);
        }
    }

    return <>
        <div className="farm-gifts" style={{bottom: floorHeight}}>
            {gift?.giftId && <button type="button" className="farm-gift" data-farm-control
                                     style={{left: `${(gift.position ?? 0.5) * 100}%`}}
                                     aria-label={`선물 줍기, ${gift.reward}포인트`} title={`선물 줍기 · ${gift.reward}P`}
                                     disabled={busy}
                                     onPointerEnter={() => window.desktop?.setClickThrough(false)}
                                     onPointerLeave={() => window.desktop?.setClickThrough(true)}
                                     onFocus={() => window.desktop?.setClickThrough(false)}
                                     onBlur={() => window.desktop?.setClickThrough(true)}
                                     onClick={() => void collect()}>
                <img src={giftImage} width="32" height="32" alt="" draggable={false}/>
            </button>}
        </div>
        {notice && <p className="farm-gift-notice" role="status">{notice}</p>}
    </>;
}
