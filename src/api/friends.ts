import {useCallback, useEffect, useRef, useState} from 'react';
import {auth} from './auth';
import type {CareAnimal} from './care';
import type {FloorTile} from '../game/FarmFloor';
import type {AnimalSprite} from '../game/FarmAnimalSprite';

export type Friend = {id: string; nickname: string; farmName: string; grade: string; greeted: boolean; gifted: boolean; petted: boolean; giftFull: boolean; available: boolean};
export type FriendState = {code: string; friends: Friend[]; requests: {id: string; nickname: string; farmName: string; grade: string; incoming: boolean; available: boolean}[]; unread: boolean; serverTime: string; nextResetAt: string};
export type FriendNews = {id: string; actorId: string | null; farmName: string | null; kind: 'GREET' | 'PET' | 'GIFT'; animalName: string | null; amount: number; giftId: string | null; pendingGift: boolean; createdAt: string; unread: boolean};
export type FriendStatus = {unread: boolean; gifts: {id: string; sender: string; toyName: string; position: number}[]; serverTime: string; nextResetAt: string};
export type FriendVisit = {memberId: string; nickname: string; farmName: string; grade: string; floor: FloorTile | null;
    decorations: {id: string; position: number; sprite: FloorTile | null}[];
    animals: {state: CareAnimal; sprite: AnimalSprite | null}[]; petted: boolean; serverTime: string};

export function friendsChanged() {
    window.dispatchEvent(new Event('friends-changed'));
    window.dispatchEvent(new Event('profile-refresh'));
    window.dispatchEvent(new Event('care-changed'));
}

export async function visitFriend(id: string) {
    if (window.desktop) {
        if (!await window.desktop.visitFarm(id)) throw new Error('농장을 열지 못했어요. 다시 시도해주세요.');
    } else {
        // Browser development uses the same session in this tab.
        window.location.href = '/?view=farm&friend=' + encodeURIComponent(id);
    }
}

export function useFriendStatus(enabled = true) {
    const [status, setStatus] = useState<FriendStatus | null>(null);
    const [error, setError] = useState('');
    const generation = useRef(0);
    const refresh = useCallback(async () => {
        if (!enabled || document.hidden) return;
        const current = ++generation.current;
        try {
            const result = await auth<FriendStatus>('friend-status');
            if (current === generation.current) { setStatus(result); setError(''); }
        } catch (e) {
            if (current === generation.current) setError((e as Error).message);
        }
    }, [enabled]);
    useEffect(() => {
        if (!enabled) { setStatus(null); return; }
        void refresh();
        const update = () => { void refresh(); };
        const timer = window.setInterval(update, 60000);
        for (const event of ['focus', 'online', 'friends-changed']) window.addEventListener(event, update);
        document.addEventListener('visibilitychange', update);
        const unsubscribe = window.desktop?.onInventoryChanged(update);
        return () => {
            generation.current++;
            clearInterval(timer);
            for (const event of ['focus', 'online', 'friends-changed']) window.removeEventListener(event, update);
            document.removeEventListener('visibilitychange', update);
            unsubscribe?.();
        };
    }, [refresh, enabled]);
    useEffect(() => {
        if (!status || !enabled) return;
        const delay = Math.max(100, Date.parse(status.nextResetAt) - Date.parse(status.serverTime));
        const timer = window.setTimeout(() => void refresh(), delay);
        return () => clearTimeout(timer);
    }, [status, enabled, refresh]);
    return {status, error, refresh};
}

export function groupNews(news: FriendNews[]) {
    const groups = new Map<string, FriendNews[]>();
    for (const entry of news) {
        // UTC midnight is the common Korean 09:00 reset.
        const key = entry.kind === 'GIFT' || !entry.actorId ? entry.id : entry.actorId + ':' + entry.createdAt.slice(0, 10);
        const rows = groups.get(key) ?? [];
        rows.push(entry); groups.set(key, rows);
    }
    return [...groups.values()].sort((a,b) => Date.parse(b[0].createdAt) - Date.parse(a[0].createdAt));
}
