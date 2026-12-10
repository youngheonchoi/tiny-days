import {useRef, useState} from 'react';
import {auth} from '../api/auth';

type Receipt = {code: string; points: string; items: {name: string; type: string; quantity: string}[]};
const number = (value: string) => BigInt(value).toLocaleString('ko-KR');

export default function CouponForm() {
    const lock = useRef(false);
    const [code, setCode] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [receipt, setReceipt] = useState<Receipt | null>(null);

    async function submit(event: React.FormEvent) {
        event.preventDefault();
        if (lock.current || !code.trim()) return;
        lock.current = true;
        setBusy(true);
        setError('');
        setReceipt(null);
        try {
            const result = await auth<Receipt>('redeem-coupon', {code: code.trim()});
            setReceipt(result);
            setCode('');
            window.dispatchEvent(new Event('care-changed'));
        } catch (e) {
            setError((e as Error).message);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }

    return <div id="coupon-form" className="coupon-form">
                <form onSubmit={submit} aria-busy={busy}>
                    <div className="coupon-input-row">
                        <input id="coupon-code" value={code} onChange={event => {setCode(event.target.value); setError('');}}
                               autoComplete="off" autoCapitalize="characters" spellCheck={false} maxLength={40}
                               placeholder="쿠폰번호를 입력해주세요" aria-label="쿠폰번호" disabled={busy} required
                               aria-invalid={Boolean(error)} aria-describedby={error ? 'coupon-error' : undefined}/>
                        <button type="submit" className="primary" disabled={busy || !code.trim()}>{busy ? '확인하는 중…' : '확인'}</button>
                    </div>
                    {error && <p id="coupon-error" className="coupon-error" role="alert">{error}</p>}
                </form>
            {receipt && <div className="coupon-receipt" role="status">
                <h3>쿠폰 보상을 받았어요</h3>
                <p><strong>{receipt.code}</strong> 쿠폰을 사용했어요.</p>
                <ul className="coupon-rewards" aria-label="받은 보상">
                    {receipt.points !== '0' && <li><span>포인트</span><strong>{number(receipt.points)} P</strong></li>}
                    {receipt.items.map((item, index) => <li key={index}><span>{item.name}</span><strong>{number(item.quantity)}개</strong></li>)}
                </ul>
                {receipt.items.length > 0 && <p>아이템은 가방에서 확인할 수 있어요.</p>}
            </div>}
    </div>;
}
