import {useEffect, useState} from 'react';

export default function WindowOpacity() {
    const [value, setValue] = useState(100);
    const [ready, setReady] = useState(false);

    useEffect(() => {
        let disposed = false;
        window.desktop?.getDashboardOpacity().then(current => {
            if (!disposed && current !== null) {
                setValue(current);
                setReady(true);
            }
        }).catch(() => {
        });
        return () => {
            disposed = true;
        };
    }, []);

    if (!window.desktop) return null;

    return <label className="window-opacity" title="0%에서도 창은 희미하게 보여요">
        <span>투명도</span>
        <input type="range" min="0" max="100" step="1" value={value} disabled={!ready}
               aria-label="창 투명도" aria-valuetext={`${value}%${value === 0 ? ' (최소 불투명도 10%)' : ''}`}
               onChange={event => {
                   const next = Number(event.currentTarget.value);
                   setValue(next);
                   window.desktop?.setDashboardOpacity(next);
               }}/>
        <output>{value}%</output>
    </label>;
}
