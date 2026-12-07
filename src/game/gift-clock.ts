export type GiftState = {
    giftId: string | null;
    position: number;
    reward: number;
    remaining: number;
    points: string;
    collected: boolean;
    lastCollectedId: string | null;
    serverTime: string;
};

export const GIFT_HOUR = 3_600_000;
const DAY = 24 * GIFT_HOUR;

// Shared with FarmGiftService: the ID names an hour, never authorizes a reward.
export function hourlyGiftId(now: number) {
    return '00000000-0000-4000-8000-' + Math.floor(now / GIFT_HOUR).toString(16).padStart(12, '0');
}

export function giftAt(state: GiftState, now: number): GiftState {
    const remaining = Math.floor(now / DAY) > Math.floor(Date.parse(state.serverTime) / DAY) ? 5 : state.remaining;
    const id = hourlyGiftId(now);
    return {
        ...state, remaining,
        giftId: remaining > 0 && id !== state.lastCollectedId ? id : null,
        position: 0.15 + (Math.floor(now / GIFT_HOUR) % 71) / 100,
    };
}
