import {useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import type {Profile} from '../api/auth';
import FarmGradeIcon from './FarmGradeIcon';
import Toast from './Toast';
import MenuTitle from './MenuTitle';
import CouponDialog from './CouponDialog';

type Overview = {
    profile: Profile;
    email: string;
    joinedAt: string;
    lastLoginAt: string | null;
    farmCreatedAt: string | null;
    nextGrade: string | null;
    nextGradeExperience: string | null;
    remainingExperience: string;
    experiencePoints: string;
    gradeProgress: number;
};
const date = (value: string | null) => value ? new Intl.DateTimeFormat('ko-KR', {
    timeZone: 'Asia/Seoul',
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit'
}).format(new Date(value)) : '—';
const number = (value: string) => /^-?\d+$/.test(value) ? BigInt(value).toLocaleString('ko-KR') : value;

export default function AccountOverview({onWithdrawn}: { onWithdrawn: () => void }) {
    const [withdrawOpen, setWithdrawOpen] = useState(false);
    const [couponOpen, setCouponOpen] = useState(false);
    const [data, setData] = useState<Overview | null>(null);
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(true);
    const [retry, setRetry] = useState(0);
    useEffect(() => {
        let disposed = false;
        setLoading(true);
        auth<Overview>('account-overview').then(value => {
            if (!disposed) {
                setData(value);
                setError('');
            }
        })
                .catch(e => {
                    if (!disposed) setError((e as Error).message);
                })
                .finally(() => {
                    if (!disposed) setLoading(false);
                });
        return () => {
            disposed = true;
        };
    }, [retry]);
    useEffect(() => {
        const refresh = () => {
            setRetry(value => value + 1);
        };
        window.addEventListener('care-changed', refresh);
        const unsubscribe = window.desktop?.onInventoryChanged(refresh);
        return () => {
            window.removeEventListener('care-changed', refresh);
            unsubscribe?.();
        };
    }, []);
    return <section className="account-overview" aria-label="내 정보" aria-busy={loading}>
        <div className="account-overview-heading"><MenuTitle title="내 정보"/>
            <button type="button" className="secondary" disabled={loading}
                    onClick={() => setRetry(value => value + 1)}>{loading ? '불러오는 중…' : '새로고침'}</button>
        </div>
        <Toast message={error}/>
        {!data && loading && <p role="status">농장 기록을 모으고 있어요…</p>}
        {data && <>
            <div className="account-overview-summary">
                <article className="account-profile-panel"><span className="account-section-label">농장주</span>
                    <h2>{data.profile.nickname}</h2><p className="account-email">{data.email}</p><span
                            className="account-google-label">Google 계정 연결됨</span>
                    <dl>
                        <div>
                            <dt>가입일</dt>
                            <dd>{date(data.joinedAt)}</dd>
                        </div>
                        <div>
                            <dt>최근 로그인</dt>
                            <dd>{date(data.lastLoginAt)}</dd>
                        </div>
                        <div>
                            <dt>농장 시작일</dt>
                            <dd>{date(data.farmCreatedAt)}</dd>
                        </div>
                    </dl>
                </article>
                <article className="account-farm-panel"><span className="account-section-label">나의 농장</span>
                    <h2>{data.profile.farmName || '아직 농장이 없어요'}</h2>
                    {data.profile.farmName && <>
                        <div className="account-level"><FarmGradeIcon
                                grade={data.profile.farmGrade}/><strong>{data.profile.farmGradeName} 등급</strong></div>
                        <div className="account-level-progress">
                            <span>{data.nextGrade ? '다음은 ' + data.nextGrade + ' 등급' : '최고 등급에 도달했어요!'}</span><b>{Math.floor(data.gradeProgress)}%</b>
                        </div>
                        <progress aria-label="다음 등급 진행도" value={data.gradeProgress} max={100}/>
                        <p>{data.nextGrade ? number(data.remainingExperience) + ' EXP 더 모으면 등급이 올라요' : '우리 농장의 매일을 계속 채워보세요.'}</p>
                        <small>누적 경험치 · {number(data.experiencePoints)} EXP</small><br/>
                        {data.nextGradeExperience &&
                                <small>다음 등급 기준 · 누적 {number(data.nextGradeExperience)} EXP</small>}</>}
                </article>
            </div>
            <div className="account-coupon-panel">
                <div><h2>쿠폰 선물 받기</h2><p>게시판에서 받은 쿠폰으로 포인트와 아이템을 받아보세요.</p></div>
                <button type="button" className="primary" onClick={() => setCouponOpen(true)}>쿠폰 입력</button>
            </div>
            <div className="account-withdraw-footer">
                <button type="button" className="account-withdraw-button" onClick={() => setWithdrawOpen(true)}>회원탈퇴
                </button>
            </div>
        </>}
        {withdrawOpen && <WithdrawDialog onClose={() => setWithdrawOpen(false)} onWithdrawn={onWithdrawn}/>}
        {couponOpen && <CouponDialog onClose={() => setCouponOpen(false)}/>}
    </section>;
}

function WithdrawDialog({onClose, onWithdrawn}: { onClose: () => void; onWithdrawn: () => void }) {
    const dialog = useRef<HTMLDialogElement>(null);
    const [confirmation, setConfirmation] = useState('');
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const [error, setError] = useState('');
    useEffect(() => {
        const element = dialog.current;
        element?.showModal();
        return () => element?.close();
    }, []);

    async function submit(event: React.FormEvent) {
        event.preventDefault();
        if (lock.current || confirmation !== '회원탈퇴') return;
        lock.current = true;
        setBusy(true);
        setError('');
        try {
            await auth('withdraw-account', {confirmation});
            onWithdrawn();
        } catch (e) {
            setError((e as Error).message);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }

    return <dialog ref={dialog} className="auth-dialog withdraw-dialog" aria-labelledby="withdraw-title"
                   onCancel={event => {
                       event.preventDefault();
                       if (!lock.current) onClose();
                   }}>
        <section className="auth-content"><h2 id="withdraw-title">회원탈퇴</h2>
            <p>계정과 Google 연결, 농장, 포인트, 보유 동물, 가방, 도감과 개인 활동 기록이 영구 삭제됩니다. 복구할 수 없어요.</p>
            <p>보호소에 이미 맡긴 동물은 보낸 사람의 정보·이름·사유를 제거한 후 보호소에 남습니다.</p>
            <p>같은 Google 계정으로 다시 가입할 수 있지만, 새 농장으로 처음부터 시작합니다.</p>
            <form onSubmit={submit}><label htmlFor="withdraw-confirmation">계속하려면 <b>회원탈퇴</b>를 입력해주세요.</label>
                <input id="withdraw-confirmation" value={confirmation}
                       onChange={event => setConfirmation(event.target.value)} autoComplete="off" maxLength={4}
                       disabled={busy} autoFocus/>
                <Toast message={error}/>
                <div className="withdraw-actions">
                    <button className="secondary" type="button" disabled={busy} onClick={onClose}>취소</button>
                    <button type="submit" className="account-withdraw-button"
                            disabled={busy || confirmation !== '회원탈퇴'}>{busy ? '삭제하는 중…' : '영구 삭제하고 탈퇴'}</button>
                </div>
            </form>
        </section>
    </dialog>;
}
