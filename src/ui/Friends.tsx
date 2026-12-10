import {useCallback, useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import type {AuthOperation} from '../api/auth';
import {friendsChanged, groupNews, visitFriend} from '../api/friends';
import type {Friend, FriendNews, FriendState} from '../api/friends';
import FarmGradeIcon from './FarmGradeIcon';
import FriendIcon from './FriendIcon';
import Toast from './Toast';
import type {ReactNode} from 'react';

type Toy = {id: string; name: string; available: string; grade: string};
type Choice = {kind: 'remove'; friend: Friend} | {kind: 'gift'; friend: Friend};

function Dialog({title, children, close, busy}: {title: string; children: ReactNode; close: () => void; busy: boolean}) {
    const ref = useRef<HTMLDialogElement>(null);
    useEffect(() => { const el=ref.current; el?.showModal(); return () => el?.close(); }, []);
    return <dialog ref={ref} className="auth-dialog friend-dialog" aria-labelledby="friend-dialog-title" onCancel={e => {e.preventDefault(); if(!busy) close();}}>
        <section className="auth-content"><h2 id="friend-dialog-title">{title}</h2>{children}</section>
    </dialog>;
}

export default function Friends() {
    const [state, setState] = useState<FriendState | null>(null);
    const [tab, setTab] = useState<'friends' | 'news'>('friends');
    const [news, setNews] = useState<FriendNews[]>([]);
    const [code, setCode] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [notice, setNotice] = useState('');
    const [noticeVersion, setNoticeVersion] = useState(0);
    const [choice, setChoice] = useState<Choice | null>(null);
    const [toys, setToys] = useState<Toy[]>([]);
    const [toy, setToy] = useState('');
    const requestId = useRef(crypto.randomUUID());
    const mutating = useRef(false), generation = useRef(0), alive = useRef(true);
    const refresh = useCallback(async () => {
        const sequence = ++generation.current;
        try {
            const value = await auth<FriendState>('friends');
            if (!alive.current || sequence !== generation.current) return;
            setState(value);
            if (tab === 'news') {
                const result = await auth<{news: FriendNews[]; serverTime: string}>('friend-news');
                if (!alive.current || sequence !== generation.current) return;
                setNews(result.news);
                await auth('friend-read', {through: result.serverTime});
                if (alive.current && sequence === generation.current) {
                    setState(previous => previous ? {...previous, unread: false} : previous);
                    window.dispatchEvent(new Event('friends-changed'));
                }
            }
        } catch (e) { if (alive.current && sequence === generation.current) setError((e as Error).message); }
    }, [tab]);
    useEffect(() => {
        alive.current=true;
        void refresh();
        const update = () => { if(!document.hidden && !mutating.current) void refresh(); };
        const timer = window.setInterval(update, 60000);
        window.addEventListener('focus', update); window.addEventListener('online', update);
        document.addEventListener('visibilitychange',update);
        return () => { alive.current=false; generation.current++; clearInterval(timer); window.removeEventListener('focus',update); window.removeEventListener('online',update); document.removeEventListener('visibilitychange',update); };
    }, [refresh]);
    useEffect(() => {
        if (!state) return;
        const timer=window.setTimeout(() => void refresh(), Math.max(100,Date.parse(state.nextResetAt)-Date.parse(state.serverTime)));
        return () => clearTimeout(timer);
    }, [state,refresh]);

    async function run(work: () => Promise<void>) {
        if (mutating.current) return;
        mutating.current=true; setBusy(true); setError(''); setNotice('');
        try { await work(); friendsChanged(); }
        catch(e) { setError((e as Error).message); }
        finally { await refresh(); mutating.current=false; if(alive.current) setBusy(false); }
    }
    async function action(operation: AuthOperation, id: string) { await auth(operation,{id}); }
    async function openGift(friend: Friend) {
        await run(async () => {
            const value=await auth<Toy[]>('friend-toys'); setToys(value); setToy(value[0]?.id ?? ''); requestId.current=crypto.randomUUID();
            setChoice({kind:'gift',friend});
        });
    }
    async function copyFriendCode() {
        if (!state) return;
        try {
            await navigator.clipboard.writeText(state.code);
            setError('');
            setNotice('친구 코드를 복사 했어요');
        } catch {
            setNotice('');
            setError('복사하지 못했어요. 코드를 선택해 복사해주세요.');
        }
        setNoticeVersion(value => value + 1);
    }
    const friendIds = new Set(state?.friends.map(f=>f.id));
    return <section className="friends-page">
        <div className="inventory-categories" role="tablist" aria-label="친구 메뉴">
            <button className="secondary" role="tab" aria-selected={tab==='friends'} onClick={()=>setTab('friends')}>친구 {state?.friends.length ?? 0}/30</button>
            <button className="secondary" role="tab" aria-selected={tab==='news'} onClick={()=>setTab('news')}>받은 소식 {state?.unread && <span className="friend-dot" aria-label="새 소식"/>}</button>
        </div>
        <Toast key={noticeVersion} message={choice ? '' : error || notice}
               action={error && !state ? {label: '다시 확인', onClick: () => {setError(''); void refresh();}} : undefined}/>
        {!state ? <p>친구 목록을 불러오고 있어요.</p> : tab==='friends' ? <>
            <div className="friend-code-panel">
                <div><span>나의 친구 코드</span><div className="friend-code-value"><strong>{state.code}</strong><button className="friend-code-copy" aria-label="친구 코드 복사" title="친구 코드 복사" onClick={()=>void copyFriendCode()}><svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V4a1 1 0 0 0-1-1H4a1 1 0 0 0-1 1v11a1 1 0 0 0 1 1h4"/></svg></button></div></div>
                <form onSubmit={e=>{
                    e.preventDefault();
                    if (busy) return;
                    setNoticeVersion(value => value + 1);
                    setNotice('');
                    const friendCode = code.trim();
                    if (!/^[A-Za-z0-9]{16}$/.test(friendCode)) {
                        setError('친구 코드 16자리를 입력해주세요.');
                        return;
                    }
                    if (state.friends.length >= 30) {
                        setError('친구는 최대 30명까지 추가할 수 있어요.');
                        return;
                    }
                    void run(async()=>{await auth('friend-request',{code: friendCode}); setCode(''); setNotice('친구 요청을 보냈어요.');});
                }}>
                    <label className="sr-only" htmlFor="friend-code">상대 친구 코드</label><input id="friend-code" value={code} placeholder="친구 코드 16자리" autoComplete="off" disabled={busy} onChange={e=>{setCode(e.target.value.trim()); setError('');}}/>
                    <button type="submit" className="primary" disabled={busy}>친구 요청</button>
                </form>
            </div>
            <div className="friend-list" aria-label="친구 목록">
                {state.requests.map(r=><div className="friend-row friend-request-row" key={r.id}>
                    <FarmGradeIcon grade={r.grade}/><div className="friend-name"><strong>{r.farmName} 농장</strong></div>
                    <div className="friend-actions">
                        {r.incoming ? <>
                            <button className="primary" disabled={busy || !r.available || state.friends.length>=30} onClick={()=>void run(()=>action('friend-accept',r.id))}>수락</button>
                            <button className="secondary" disabled={busy} onClick={()=>void run(()=>action('friend-decline',r.id))}>거절</button>
                        </> : <button className="secondary" disabled={busy} onClick={()=>void run(()=>action('friend-remove',r.id))}>요청 취소</button>}
                    </div>
                </div>)}
                {state.friends.length===0 && state.requests.length===0 && <div className="friend-empty">친구 코드로 친구를 추가해보세요.<br/>서로 인사를 나누고 농장에 놀러 갈 수 있어요.</div>}
                {state.friends.map(f=><div className="friend-row" key={f.id}>
                    <FarmGradeIcon grade={f.grade}/><div className="friend-name"><strong>{f.farmName} 농장</strong></div>
                    <div className="friend-actions">
                        <button className="friend-icon-button" aria-label={f.greeted?'오늘 인사 완료':`${f.farmName} 농장에 인사 · 함께 +10P`} title={f.greeted?'오늘 인사를 보냈어요':'인사하기 · 서로 +10P'} disabled={busy || !f.available || f.greeted} onClick={()=>void run(async()=>{await action('friend-greet',f.id); setNotice('인사를 보냈어요. 서로 10포인트를 받았어요.');})}><FriendIcon kind="greet"/>{f.greeted && <span className="friend-done">✓</span>}</button>
                        <button className="friend-icon-button" aria-label={`${f.farmName} 농장에 선물하기`} title={f.gifted?'오늘 이 친구에게 선물을 보냈어요':f.giftFull?'친구가 받을 수 있는 선물이 가득 찼어요':'장난감 선물하기'} disabled={busy || !f.available || f.gifted || f.giftFull} onClick={()=>void openGift(f)}><FriendIcon kind="gift"/></button>
                        <button className="friend-icon-button" aria-label={`${f.farmName} 농장 방문`} title="농장 방문" disabled={busy || !f.available} onClick={()=>void run(()=>visitFriend(f.id))}><FriendIcon kind="visit"/></button>
                        <button className="friend-icon-button friend-remove" aria-label={`${f.farmName} 농장 친구 삭제`} title="친구 삭제" disabled={busy} onClick={()=>setChoice({kind:'remove',friend:f})}><FriendIcon kind="remove"/></button>
                    </div>
                </div>)}
            </div>
        </> : <div className="friend-news" aria-label="받은 소식">
            <p className="friend-help">최근 30일 소식을 보여드려요.</p>
            {news.length===0 && <div className="friend-empty">아직 받은 소식이 없어요.</div>}
            {groupNews(news).map(rows=><article className="friend-news-row" key={rows[0].id}>
                <div><strong>{rows[0].farmName ? `${rows[0].farmName} 농장` : rows[0].actorId ? '농장 없음' : '탈퇴한 농장'}</strong>{rows.map(n=><p key={n.id}>{n.kind==='GREET'?`인사를 보냈어요 · +${n.amount}P`:n.kind==='PET'?`${n.animalName ?? '동물'}를 쓰다듬었어요 · 친밀도 +${n.amount}`:'장난감 선물을 보냈어요'}</p>)}<time dateTime={rows[0].createdAt}>{new Date(rows[0].createdAt).toLocaleString('ko-KR',{timeZone:'Asia/Seoul'})}</time></div>
                <div className="friend-news-actions">{rows.some(n=>n.kind==='GIFT'&&n.pendingGift) && <button className="primary" disabled={busy} onClick={()=>void run(async()=>{if(window.desktop) await window.desktop.openFarm(); else window.location.href='/?view=farm';})}>선물 확인</button>}
                    {rows[0].actorId && friendIds.has(rows[0].actorId) && <button className="secondary" disabled={busy} onClick={()=>void run(()=>visitFriend(rows[0].actorId!))}>농장 방문</button>}</div>
            </article>)}
        </div>}
        {choice && <Dialog title={choice.kind==='gift'?'장난감 선물하기':'친구 삭제'} busy={busy} close={()=>setChoice(null)}>
            {choice.kind==='gift' ? <><p><strong>{choice.friend.farmName} 농장</strong>에 장난감 1개를 보내요.<br/>보내는 즉시 내 가방에서 빠져요.</p>
                <label htmlFor="friend-toy">사용하지 않는 장난감</label><select id="friend-toy" value={toy} disabled={busy} onChange={e=>{setToy(e.target.value); requestId.current=crypto.randomUUID();}}>{toys.map(t=><option key={t.id} value={t.id}>{t.name} · {t.available}개</option>)}</select>
                {toys.length===0 && <p>선물할 수 있는 장난감이 없어요.</p>}
            </> : <p><strong>{choice.friend.farmName} 농장</strong>과 친구를 끊을까요?</p>}
            <Toast message={error}/>
            <div className="withdraw-actions"><button className="secondary" disabled={busy} onClick={()=>setChoice(null)}>취소</button><button className="primary" disabled={busy || (choice.kind==='gift' && (!toy || Boolean(state?.friends.find(f=>f.id===choice.friend.id)?.giftFull) || Boolean(state?.friends.find(f=>f.id===choice.friend.id)?.gifted)))} onClick={()=>void run(async()=>{
                if(choice.kind==='gift') { await auth('friend-send',{id:choice.friend.id,itemId:toy,requestId:requestId.current}); setNotice('선물을 보냈어요. 친구 농장에 상자가 도착했어요.'); }
                else { await action('friend-remove',choice.friend.id); setNotice('친구를 삭제했어요.'); }
                setChoice(null);
            })}>{busy?'처리 중…':choice.kind==='gift'?'선물 보내기':'친구 삭제'}</button></div>
        </Dialog>}
    </section>;
}
