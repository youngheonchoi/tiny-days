import {useEffect, useRef, useState} from 'react';
import {auth} from '../api/auth';
import Toast from './Toast';

type Post = {
    id: string;
    category: 'NOTICE' | 'EVENT' | 'UPDATE' | 'GENERAL';
    title: string;
    content?: string;
    views?: number;
    createdAt: string
};
type PostPage = { items: Post[]; page: number; totalPages: number; totalElements: number };
const seoulDate = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Seoul',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
});
const isToday = (date: string) => seoulDate.format(new Date(date)) === seoulDate.format(new Date());
const labels = {NOTICE: '공지사항', EVENT: '이벤트', UPDATE: '업데이트', GENERAL: '일반'};
const day = (date: string) => new Intl.DateTimeFormat('ko-KR', {
    timeZone: 'Asia/Seoul',
    month: '2-digit',
    day: '2-digit'
}).format(new Date(date));
export default function DashboardBoard() {
    const [category, setCategory] = useState<Post['category']>('NOTICE');
    const [page, setPage] = useState(0);
    const [retry, setRetry] = useState(0);
    const [data, setData] = useState<PostPage | null>(null);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState('');
    const [selected, setSelected] = useState<Post | null>(null);
    const detailRequest = useRef(0);
    useEffect(() => {
        let disposed = false;
        setLoading(true);
        setError('');
        auth<PostPage>('board-posts', {page: String(page), category}).then(value => {
            if (!disposed) {
                setData(value);
                setError('');
            }
        })
                .catch(() => {
                    if (!disposed) setError('게시물을 불러오지 못했어요. 잠시 후 다시 시도해주세요.');
                })
                .finally(() => {
                    if (!disposed) setLoading(false);
                });
        return () => {
            disposed = true;
        };
    }, [page, retry, category]);
    useEffect(() => {
        const refresh = () => {
            if (!document.hidden) setRetry(value => value + 1);
        };
        window.addEventListener('focus', refresh);
        const timer = window.setInterval(refresh, 60000);
        return () => {
            window.removeEventListener('focus', refresh);
            clearInterval(timer);
            detailRequest.current++;
        };
    }, []);

    async function open(post: Post) {
        const request = ++detailRequest.current;
        setSelected(post);
        try {
            const value = await auth<Post>('board-post', {id: post.id});
            if (request === detailRequest.current) setSelected(value);
        } catch {
            if (request === detailRequest.current) {
                setSelected(null);
                setError('게시물을 찾을 수 없거나 불러오지 못했어요.');
                setRetry(value => value + 1);
            }
        }
    }

    return <article className="dashboard-board" aria-label="농장 소식">
        <h2 className="dashboard-board-title">소식</h2>
        <div className="dashboard-board-heading">
            <div className="board-category-menu" role="group"
                 aria-label="게시판 종류">{(Object.keys(labels) as Post['category'][]).map(value => <button type="button"
                                                                                                       key={value}
                                                                                                       aria-pressed={category === value}
                                                                                                       onClick={() => {
                                                                                                           if (category !== value) {
                                                                                                               setCategory(value);
                                                                                                               setPage(0);
                                                                                                               setData(null);
                                                                                                               setLoading(true);
                                                                                                           }
                                                                                                       }}>{labels[value]}</button>)}</div>
            <button type="button" className="text-button" disabled={loading} title="새로고침" aria-label="게시물 새로고침"
                    onClick={() => setRetry(value => value + 1)}>새로고침
            </button>
        </div>
        <Toast message={error}/>
        <ul className="dashboard-post-list" aria-busy={loading}>
            {data?.items.map(post => <li key={post.id}>
                <button type="button" onClick={() => void open(post)}><span
                        className={'post-category post-' + post.category}>{labels[post.category]}</span><span
                        className="post-title">{post.title}</span>{isToday(post.createdAt) &&
                        <span className="post-new" aria-label="오늘 등록된 게시물">New</span>}
                    <time dateTime={post.createdAt}>{day(post.createdAt)}</time>
                </button>
            </li>)}
            {!loading && error && !data?.items.length &&
                    <li className="dashboard-post-placeholder" role="status">소식을 불러오지 못했어요. 새로고침해주세요.</li>}
            {!data && loading && <li className="dashboard-post-placeholder" role="status">소식을 불러오는 중…</li>}
            {!loading && !error && !data?.items.length &&
                    <li className="dashboard-post-placeholder">아직 등록된 소식이 없어요.</li>}
        </ul>
        <nav className="dashboard-post-pages" aria-label="소식 페이지">
            <button type="button" disabled={loading || !data || data.page === 0}
                    onClick={() => setPage(Math.max(0, (data?.page || 0) - 1))}>이전
            </button>
            <span>{(data?.page || 0) + 1} / {data?.totalPages || 1}</span>
            <button type="button" disabled={loading || !data || data.page + 1 >= data.totalPages}
                    onClick={() => setPage((data?.page || 0) + 1)}>다음
            </button>
        </nav>
        {selected && <PostDialog post={selected} onClose={() => {
            detailRequest.current++;
            setSelected(null);
        }}/>}
    </article>;
}

function PostDialog({post, onClose}: { post: Post; onClose: () => void }) {
    const dialog = useRef<HTMLDialogElement>(null);
    useEffect(() => {
        const element = dialog.current;
        element?.showModal();
        return () => element?.close();
    }, []);
    return <dialog ref={dialog} className="post-dialog" aria-labelledby="post-heading" onCancel={event => {
        event.preventDefault();
        onClose();
    }}>
        <button type="button" className="post-dialog-close" aria-label="게시물 닫기" onClick={onClose}>×</button>
        <span className={'post-category post-' + post.category}>{labels[post.category]}</span><h2
            id="post-heading">{post.title}</h2>
        <div className="post-detail-meta">
            <time dateTime={post.createdAt}>{new Intl.DateTimeFormat('ko-KR', {
                timeZone: 'Asia/Seoul',
                dateStyle: 'long'
            }).format(new Date(post.createdAt))}</time>
            <span>조회수 {post.views === undefined ? '…' : post.views.toLocaleString('ko-KR')}</span></div>
        {post.content === undefined ? <p role="status">내용을 불러오는 중…</p> :
                <div className="post-dialog-content">{post.content}</div>}
    </dialog>;
}
