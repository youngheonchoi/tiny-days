import {useCallback, useEffect, useRef, useState} from 'react';
import {auth} from './auth';
import type {Profile} from './auth';
import type {Animal} from '../ui/AnimalCard';
import {animalAt} from './care-clock';
import {createActivationRefresh} from './activation-refresh';
import sickBubble from '../assets/bubbles/sick.png';
import hungryBubble from '../assets/bubbles/hungry.png';
import heartBubble from '../assets/bubbles/heart.png';
import growBubble from '../assets/bubbles/grow.png';

export type CareAnimal = Animal & {
    ownedAnimalId: string; fullness: number; health: number; intimacy: number;
    bubble: 'HEALTH' | 'HUNGER' | 'PET' | 'GROW' | null; nextPetAt: string | null; nextCheckAt: string;
    toyItemId: string | null; canGrow: boolean; evolved: boolean; carePoints: number; petGain: number; canName: boolean; serverTime?: string; walkEndsAt: string | null;
};
export type CareItem = {
    id: string; name: string; description: string; type: 'TOY' | 'STRUCTURE' | 'MAP_TILE'; price: string;
    hasImage: boolean; grade: string; intimacyGain: number; quantity: string; equipped: string
};
export type CareAction = 'feed' | 'pet' | 'heal' | 'toy' | 'grow';
export type CareResult = { animals: CareAnimal[]; points: string; message: string };
// Viewports exclude transparent export margins while keeping the supplied PNGs unchanged.
export const bubbles = {
    HEALTH: {image: sickBubble, label: '아파요 · 치료해주세요', width: 1263, height: 1246, viewBox: '228 265 806 789'},
    HUNGER: {image: hungryBubble, label: '배고파요 · 먹이를 주세요', width: 1254, height: 1254, viewBox: '178 236 899 839'},
    PET: {image: heartBubble, label: '쓰다듬어 주세요', width: 1261, height: 1247, viewBox: '226 288 809 770'},
    GROW: {image: growBubble, label: '성장할 수 있어요', width: 1261, height: 1247, viewBox: '245 269 772 752'},
};

export function useAnimalCare(loadItems = true, {loadAnimals = true}: {loadAnimals?: boolean} = {}) {
    const [snapshot, setSnapshot] = useState<{animals: CareAnimal[]; receivedAt: number}>({animals: [], receivedAt: 0});
    const [clock, setClock] = useState(() => performance.now());
    const setAnimals = (animals: CareAnimal[]) => {
        const receivedAt = performance.now();
        setSnapshot({animals, receivedAt});
        setClock(receivedAt);
    };
    const animals = snapshot.animals.map(animal => animalAt(animal,
        Date.parse(animal.serverTime ?? '') + Math.max(0, clock - snapshot.receivedAt)));
    const [items, setItems] = useState<CareItem[]>([]);
    const [capacity, setCapacity] = useState<number | null>(null);
    const [loading, setLoading] = useState(true);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [actionError, setActionError] = useState('');
    const [message, setMessage] = useState('');
    const alive = useRef(false), mutating = useRef(false), generation = useRef(0);
    const refresh = useCallback(async () => {
        if (mutating.current) return;
        const current = ++generation.current;
        try {
            const list = loadAnimals ? await auth<CareAnimal[]>('owned-animals') : null;
            const details = loadItems;
            const shop = details ? await auth<CareItem[]>(loadAnimals ? 'care-equipment' : 'care-shop') : null;
            const profile = details && loadAnimals ? await auth<Profile>('state') : null;
            if (details && alive.current && current === generation.current) setCapacity(profile?.animalCapacity ?? null);
            if (alive.current && current === generation.current) {
                if (list) setAnimals(list);
                if (shop) setItems(shop);
                setError('');
            }
        } catch (e) {
            if (alive.current && current === generation.current) setError((e as Error).message);
        } finally {
            if (alive.current && current === generation.current) setLoading(false);
        }
    }, [loadItems, loadAnimals]);
    useEffect(() => {
        alive.current = true;
        const update = () => {
            if (!document.hidden) void refresh();
        };
        const activationChanged = createActivationRefresh(
            () => !document.hidden && document.hasFocus(), update);
        void refresh();
        window.addEventListener('online', update);
        window.addEventListener('focus', activationChanged);
        window.addEventListener('blur', activationChanged);
        window.addEventListener('care-changed', update);
        document.addEventListener('visibilitychange', activationChanged);
        const unsubscribe = window.desktop?.onAnimalsChanged(update);
        const unsubscribeInventory = window.desktop?.onInventoryChanged(update);
        return () => {
            alive.current = false;
            generation.current++;
            window.removeEventListener('online', update);
            window.removeEventListener('focus', activationChanged);
            window.removeEventListener('blur', activationChanged);
            window.removeEventListener('care-changed', update);
            document.removeEventListener('visibilitychange', activationChanged);
            unsubscribe?.();
            unsubscribeInventory?.();
        };
    }, [refresh]);

    useEffect(() => {
        const ends = snapshot.animals.filter(a => a.walkEndsAt).map(a =>
            Date.parse(a.walkEndsAt!) - Date.parse(a.serverTime ?? '') - (performance.now() - snapshot.receivedAt));
        if (!ends.length) return;
        const timer = window.setTimeout(() => { if (!document.hidden) void refresh(); }, Math.max(50, Math.min(...ends) + 50));
        return () => window.clearTimeout(timer);
    }, [snapshot, refresh]);

    useEffect(() => {
        if (!loadAnimals) return;
        // Local repaint only; no server requests from this timer.
        const timer = window.setInterval(() => {
            if (!document.hidden) setClock(performance.now());
        }, 1000);
        return () => window.clearInterval(timer);
    }, [loadAnimals]);

    async function change(operation: () => Promise<string>) {
        if (mutating.current) return false;
        mutating.current = true;
        generation.current++;
        setBusy(true);
        setActionError('');
        setMessage('');
        let success = false;
        try {
            const message = await operation();
            if (alive.current) setMessage(message);
            success = true;
        } catch (e) {
            if (alive.current) setActionError((e as Error).message);
        } finally {
            mutating.current = false;
            if (alive.current) setBusy(false);
            window.dispatchEvent(new Event('care-changed'));
        }
        return success;
    }

    const act = (id: string, action: CareAction, itemId = '') => {
        // A click without a visible heart is ordinary petting, even if the server's
        // hourly request becomes due between the last refresh and this click.
        if (action === 'pet' && animals.find(a => a.ownedAnimalId === id)?.bubble !== 'PET') {
            setMessage('쓰다듬었어요. 하트 말풍선이 있을 때 친밀도와 포인트를 받아요.');
            return Promise.resolve(true);
        }
        return change(async () => {
            const result = await auth<{ animals: CareAnimal[]; message: string }>('animal-care', {id, action, itemId});
            if (alive.current) setAnimals(result.animals);
            return result.message;
        });
    };
    const releaseAnimal = (id: string, reason: string) => change(async () => {
        const result = await auth<{ message: string }>('release-animal', {id, reason});
        if (alive.current) setSnapshot(current => ({...current, animals: current.animals.filter(animal => animal.ownedAnimalId !== id)}));
        return result.message;
    });
    const purchases = useRef(new Map<string, string>());
    const nameAnimal = (id: string, name: string) => change(async () => {
        const result = await auth<CareResult>('name-animal', {id, name});
        if (alive.current) setAnimals(result.animals);
        return result.message;
    });
    const receive = (result: CareResult) => {
        generation.current++;
        setAnimals(result.animals);
        setMessage(result.message);
    };
    const buy = (itemId: string) => change(async () => {
        // Retain IDs after uncertain network results, making retries safe per item.
        if (!purchases.current.has(itemId)) purchases.current.set(itemId, crypto.randomUUID());
        const result = await auth<CareItem[]>('buy-care-item', {itemId, requestId: purchases.current.get(itemId)!});
        purchases.current.delete(itemId);
        if (alive.current) setItems(result);
        return '아이템을 받았어요. 가방에 보관했어요.';
    });
    return {
        animals, items, capacity, loading, busy, error: actionError || error, message,
        refresh: () => {
            setActionError('');
            return refresh();
        }, receive, act, buy, nameAnimal, releaseAnimal
    };
}
