export default function FriendIcon({kind}: {kind: 'greet' | 'gift' | 'visit' | 'remove'}) {
    return <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        {kind === 'remove' ? <path d="m6 6 12 12M18 6 6 18"/> : kind === 'visit' ? <><path d="m3 10 9-7 9 7v10H3Z"/><path d="M9 20v-7h6v7M3 10h18"/></> : kind === 'gift' ? <><path d="M3 8h18v4H3zM5 12v9h14v-9M12 8v13"/><path d="M12 8C4 9 5 1 9 3c2 1 3 5 3 5Zm0 0c8 1 7-7 3-5-2 1-3 5-3 5Z"/></> : <><path d="M8 12V5a1.5 1.5 0 0 1 3 0v6-8a1.5 1.5 0 0 1 3 0v8-6a1.5 1.5 0 0 1 3 0v7-3a1.5 1.5 0 0 1 3 0v6c0 4-3 7-7 7-3 0-5-2-7-5l-2-3c-1-2 1-3 2-2l2 2"/><path d="M3 5 1 3M20 3l2-2"/></>}
    </svg>;
}
