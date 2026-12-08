import {useCallback, useEffect, useRef, useState} from 'react';
import {auth} from './auth';
import {basketAt} from '../game/basket-clock';
import type {BasketState} from '../game/basket-clock';

export function useBaskets(enabled = true) {
    const [state, setState] = useState<BasketState | null>(null);
    const [now, setNow] = useState(0);
    const [error, setError] = useState('');
    const [busy, setBusy] = useState(false);
    const alive = useRef(false), lock = useRef(false), generation = useRef(0);
    const anchor = useRef({server: 0, local: 0});
    const receive = useCallback((value: BasketState) => {
        anchor.current = {server: Date.parse(value.serverTime), local: performance.now()};
        setState(value);
        setNow(anchor.current.server);
    }, []);
    const refresh = useCallback(async () => {
        if (!enabled || document.hidden || lock.current) return;
        const current = ++generation.current;
        try {
            const value = await auth<BasketState>('basket-visit');
            if (alive.current && current === generation.current) { receive(value); setError(''); }
        } catch (e) {
            if (alive.current && current === generation.current) setError((e as Error).message);
        }
    }, [receive, enabled]);
    useEffect(() => {
        alive.current = true;
        const update = () => void refresh();
        void refresh();
        window.addEventListener('focus', update);
        window.addEventListener('online', update);
        window.addEventListener('baskets-changed', update);
        document.addEventListener('visibilitychange', update);
        const unsubscribe = window.desktop?.onAnimalsChanged(update);
        return () => {
            alive.current = false; generation.current++;
            window.removeEventListener('focus', update);
            window.removeEventListener('online', update);
            window.removeEventListener('baskets-changed', update);
            document.removeEventListener('visibilitychange', update);
            unsubscribe?.();
        };
    }, [refresh]);
    useEffect(() => {
        if (!state) return;
        const time = anchor.current.server + performance.now() - anchor.current.local;
        const boundary = basketAt(state, time).nextChange;
        const waiting = enabled && state.baskets.some(basket => Date.parse(basket.readyAt) > time);
        const next = waiting ? Math.min(boundary, time + 1000) : boundary;
        if (!Number.isFinite(next)) return;
        // Local repaint only: arrival, expiry and readiness never send HTTP requests.
        const timer = window.setTimeout(() => setNow(anchor.current.server + performance.now() - anchor.current.local),
            Math.min(2_147_483_647, Math.max(1, next - time + 20)));
        return () => clearTimeout(timer);
    }, [state, now, enabled]);
    async function act(operation: 'basket-collect' | 'basket-open', id: string) {
        if (lock.current) return false;
        lock.current = true; setBusy(true); setError('');
        const current = ++generation.current;
        try {
            const value = await auth<BasketState>(operation, {id});
            if (alive.current && current === generation.current) receive(value);
            window.dispatchEvent(new Event('baskets-changed'));
            window.dispatchEvent(new Event('care-changed'));
            return true;
        } catch (e) {
            if (alive.current && current === generation.current) {
                setError((e as Error).message);
                try {
                    const value = await auth<BasketState>('basket-visit');
                    if (alive.current && current === generation.current) receive(value);
                } catch { /* Reconcile on the next activation. */ }
            }
            return false;
        } finally {
            lock.current = false;
            if (alive.current) setBusy(false);
        }
    }
    return {state, now, drop: state ? basketAt(state, now).id : null, error, busy, act, refresh};
}
