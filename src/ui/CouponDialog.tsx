import {useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';

type Receipt = {code: string; points: string; items: {name: string; type: string; quantity: string}[]};
const number = (value: string) => BigInt(value).toLocaleString('ko-KR');

export default function CouponDialog({onClose}: {onClose: () => void}) {
    const dialog = useRef<HTMLDialogElement>(null);
    const lock = useRef(false);
    const [code, setCode] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [receipt, setReceipt] = useState<Receipt | null>(null);
    useEffect(() => {
        const element = dialog.current;
        element?.showModal();
        return () => element?.close();
    }, []);

    async function submit(event: React.FormEvent) {
        event.preventDefault();
        if (lock.current || !code.trim()) return;
        lock.current = true;
        setBusy(true);
        setError('');
        try {
            const result = await auth<Receipt>('redeem-coupon', {code: code.trim()});
            setReceipt(result);
            window.dispatchEvent(new Event('care-changed'));
        } catch (e) {
            setError((e as Error).message);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }

    return <dialog ref={dialog} className="auth-dialog coupon-dialog" aria-labelledby="coupon-title"
                   onCancel={event => {event.preventDefault(); if (!lock.current) onClose();}}>
        <section className="auth-content">
            <span className="account-section-label">농장에 도착한 선물</span>
            <h2 id="coupon-title">{receipt ? '쿠폰 보상을 받았어요' : '쿠폰 입력'}</h2>
            {receipt ? <>
                <p><strong>{receipt.code}</strong> 쿠폰을 사용했어요.</p>
                <ul className="coupon-rewards" aria-label="받은 보상">
                    {receipt.points !== '0' && <li><span>포인트</span><strong>{number(receipt.points)} P</strong></li>}
                    {receipt.items.map((item, index) => <li key={index}><span>{item.name}</span><strong>{number(item.quantity)}개</strong></li>)}
                </ul>
                {receipt.items.length > 0 && <p>아이템은 가방에서 확인할 수 있어요.</p>}
                <div className="withdraw-actions"><button type="button" className="primary" onClick={onClose}>확인</button></div>
            </> : <>
                <p>게시판에서 안내한 쿠폰번호를 입력해주세요.<br/>같은 쿠폰은 계정당 한 번 사용할 수 있어요.</p>
                <form onSubmit={submit}>
                    <label htmlFor="coupon-code">쿠폰번호</label>
                    <input id="coupon-code" value={code} onChange={event => {setCode(event.target.value); setError('');}}
                           autoComplete="off" autoCapitalize="characters" spellCheck={false} maxLength={40}
                           placeholder="쿠폰번호를 입력해주세요" disabled={busy} autoFocus required
                           aria-invalid={Boolean(error)} aria-describedby={error ? 'coupon-error' : undefined}/>
                    {error && <p id="coupon-error" className="coupon-error" role="alert">{error}</p>}
                    <div className="withdraw-actions">
                        <button type="button" className="secondary" disabled={busy} onClick={onClose}>닫기</button>
                        <button type="submit" className="primary" disabled={busy || !code.trim()}>{busy ? '확인하는 중…' : '사용하기'}</button>
                    </div>
                </form>
            </>}
        </section>
    </dialog>;
}
