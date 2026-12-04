import {useEffect, useState} from 'react';

// 09:00 in Korea is midnight UTC.
export function nextShelterRefresh(now = Date.now()) {
    const date = new Date(now);
    return Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate() + 1);
}

export default function ShelterRefreshCountdown() {
    const [now, setNow] = useState(Date.now);
    useEffect(() => {
        const timer = window.setInterval(() => setNow(Date.now()), 1000);
        return () => window.clearInterval(timer);
    }, []);
    const seconds = Math.ceil((nextShelterRefresh(now) - now) / 1000);
    const hours = Math.floor(seconds / 3600);
    const minutes = Math.floor(seconds % 3600 / 60);
    return <small className="shelter-countdown">다음
        갱신까지 {String(hours).padStart(2, '0')}:{String(minutes).padStart(2, '0')}:{String(seconds % 60).padStart(2, '0')}</small>;
}
