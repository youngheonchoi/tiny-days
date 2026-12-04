import {useEffect, useId, useRef, useState} from 'react';
import {menuGuides} from './menu-guides';

export default function MenuTitle({title}: { title: string }) {
    const [open, setOpen] = useState(false);
    return <div className="menu-title">
        <h1>{title}</h1>
        <button type="button" className="menu-guide-button" aria-label={`${title} 가이드 보기`} title={`${title} 가이드`}
                aria-haspopup="dialog" onClick={() => setOpen(true)}>
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
                 strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <circle cx="12" cy="12" r="9"/>
                <path d="M9.5 9a2.5 2.5 0 0 1 5 .4c0 1.6-2.5 1.9-2.5 3.6"/>
                <path d="M12 16.5h.01"/>
            </svg>
        </button>
        {open && <GuideDialog title={title} onClose={() => setOpen(false)}/>}
    </div>;
}

function GuideDialog({title, onClose}: { title: string; onClose: () => void }) {
    const dialog = useRef<HTMLDialogElement>(null);
    const headingId = useId();
    useEffect(() => {
        const element = dialog.current;
        element?.showModal();
        return () => element?.close();
    }, []);
    return <dialog ref={dialog} className="menu-guide-dialog" aria-labelledby={headingId} onCancel={event => {
        event.preventDefault();
        onClose();
    }}>
        <div className="menu-guide-heading"><h2 id={headingId}>{title} 가이드</h2>
            <button type="button" className="menu-guide-close" aria-label="가이드 닫기" onClick={onClose}>×</button>
        </div>
        <div className="menu-guide-content">{menuGuides[title] || '가이드를 준비하고 있어요.'}</div>
    </dialog>;
}
