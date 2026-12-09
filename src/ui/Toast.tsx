import {useEffect, useLayoutEffect, useRef, useState} from 'react';
import {createPortal} from 'react-dom';

const stacks = new WeakMap<HTMLElement, {element: HTMLDivElement; users: number}>();

export default function Toast({message, action}: { message: string; action?: {label: string; onClick: () => void; disabled?: boolean} }) {
    const anchor = useRef<HTMLSpanElement>(null);
    const [host, setHost] = useState<HTMLElement | null>(null);
    useLayoutEffect(() => {
        // Modal dialogs occupy the top layer, above portals attached to body.
        const parent = anchor.current?.closest('dialog') ?? document.body;
        let stack = stacks.get(parent);
        if (!stack) {
            const element = document.createElement('div');
            element.className = 'toast-stack';
            parent.append(element);
            stack = {element, users: 0};
            stacks.set(parent, stack);
        }
        stack.users++;
        setHost(stack.element);
        return () => {
            if (--stack.users === 0) {
                stack.element.remove();
                stacks.delete(parent);
            }
        };
    }, []);
    const [visible, setVisible] = useState(false);
    useEffect(() => {
        setVisible(Boolean(message));
        const timer = window.setTimeout(() => setVisible(false), 3500);
        return () => window.clearTimeout(timer);
    }, [message]);

    return <><span ref={anchor} hidden/>{host && createPortal(
        <div className="toast" role="status" aria-live="polite" aria-atomic="true">
            {visible && <div className="toast-message">{message}
                {action && <button type="button" className="toast-action" data-farm-control disabled={action.disabled}
                                   onClick={action.onClick}>{action.label}</button>}
            </div>}
        </div>, host)}</>;
}
