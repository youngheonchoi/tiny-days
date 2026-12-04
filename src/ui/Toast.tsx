import {useEffect, useState} from 'react';
import {createPortal} from 'react-dom';

export default function Toast({message}: { message: string }) {
    const [visible, setVisible] = useState(false);
    useEffect(() => {
        setVisible(Boolean(message));
        const timer = window.setTimeout(() => setVisible(false), 3500);
        return () => window.clearTimeout(timer);
    }, [message]);

    return createPortal(<div className="toast" role="status" aria-live="polite" aria-atomic="true">
        {visible && <div className="toast-message">{message}</div>}
    </div>, document.body);
}
