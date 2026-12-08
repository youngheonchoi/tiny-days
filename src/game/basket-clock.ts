export type Basket = {id: string; readyAt: string};
export type BasketState = {serverTime: string; arrivalAt: string; first: boolean; baskets: Basket[]};
export const BASKET_HOUR = 3_600_000;
export const BASKET_WINDOW = 3 * BASKET_HOUR;
export const BASKET_CYCLE = 9 * BASKET_HOUR;

// Mirrors the server's missed-drop schedule. The server authorizes every collection.
export function basketAt(state: BasketState, now: number) {
    const anchor = Date.parse(state.arrivalAt);
    const arrival = state.first || now < anchor ? anchor : anchor + Math.floor((now - anchor) / BASKET_CYCLE) * BASKET_CYCLE;
    const visible = now >= arrival && (state.first || now < arrival + BASKET_WINDOW);
    const id = '00000000-0000-4000-8000-' + arrival.toString(16).padStart(12, '0');
    const changes = [now < arrival ? arrival : state.first ? Infinity : now < arrival + BASKET_WINDOW ? arrival + BASKET_WINDOW : arrival + BASKET_CYCLE,
        ...state.baskets.map(b => Date.parse(b.readyAt)).filter(t => t > now)];
    return {id: visible ? id : null, nextChange: Math.min(...changes)};
}
