import {useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import giftImage from '../assets/gift.png';
import {giftAt, GIFT_HOUR} from './gift-clock';
import type {GiftState} from './gift-clock';

export default function FarmGifts({floorHeight}: { floorHeight: number }) {
    const [gift, setGift] = useState<GiftState | null>(null);
    const [notice, setNotice] = useState('');
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const alive = useRef(false);
    const generation = useRef(0);
    // The effect owns the server-time anchor and reschedules the local hour timer.
    const receiveGift = useRef<(value: GiftState) => void>(() => {});
    useEffect(() => {
        alive.current = true;
        let snapshot: GiftState | null = null;
        let serverAt = 0, measuredAt = 0;
        let timer: number | undefined;
        let visiting = false;

        const receive = (value: GiftState) => {
            snapshot = value;
            serverAt = Date.parse(value.serverTime);
            measuredAt = performance.now();
            render();
        };
        receiveGift.current = receive;
        function render() {
            clearTimeout(timer);
            if (!snapshot || !alive.current) return;
            const now = serverAt + performance.now() - measuredAt;
            setGift(giftAt(snapshot, now));
            // Local display only: no HTTP call at the hour or daily reset.
            timer = window.setTimeout(render, GIFT_HOUR - now % GIFT_HOUR + 25);
        }
        async function visit() {
            if (document.hidden || visiting || lock.current) return;
            visiting = true;
            const current = ++generation.current;
            try {
                const value = await auth<GiftState>('gift-visit');
                if (alive.current && current === generation.current) receive(value);
            } catch { /* Retry when the farm becomes visible or reconnects. */
            } finally {
                visiting = false;
            }
        }
        const visible = () => {
            if (!document.hidden) void visit();
        };
        void visit();
        window.addEventListener('online', visible);
        document.addEventListener('visibilitychange', visible);
        return () => {
            alive.current = false;
            generation.current++;
            clearTimeout(timer);
            window.removeEventListener('online', visible);
            document.removeEventListener('visibilitychange', visible);
        };
    }, []);
    useEffect(() => {
        if (!notice) return;
        const timer = window.setTimeout(() => setNotice(''), 4000);
        return () => clearTimeout(timer);
    }, [notice]);

    async function collect() {
        if (!gift?.giftId || lock.current) return;
        lock.current = true;
        const current = ++generation.current;
        setBusy(true);
        setNotice('');
        try {
            const value = await auth<GiftState>('gift-collect', {id: gift.giftId});
            if (alive.current && current === generation.current) {
                receiveGift.current(value);
                setNotice(value.collected ? `선물을 주웠어요! +${value.reward}P` : '이미 받은 선물이에요.');
            }
            window.dispatchEvent(new Event('care-changed'));
        } catch (e) {
            if (alive.current && current === generation.current) {
                setNotice((e as Error).message);
                // Reconcile stale hours, other devices, and uncertain responses.
                try {
                    const value = await auth<GiftState>('gift-visit');
                    if (alive.current && current === generation.current) receiveGift.current(value);
                } catch { /* Retry on reopening. */ }
            }
        } finally {
            lock.current = false;
            if (alive.current) setBusy(false);
        }
    }

    return <>
        <div className="farm-gifts" style={{bottom: floorHeight}}>
            {gift?.giftId && <button type="button" className="farm-gift" data-farm-control
                                     style={{left: `${gift.position * 100}%`}}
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
