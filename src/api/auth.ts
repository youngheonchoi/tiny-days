export type Profile = {
    authenticated: boolean;
    nickname?: string;
    farmName?: string | null;
    farmGrade?: string | null;
    farmGradeName?: string | null;
    animalCapacity?: number | null;
    points?: string | null;
    totalEarnedPoints?: string | null
};
export type AuthOperation =
        'friends' | 'friend-status' | 'friend-toys' | 'friend-news' | 'friend-read' | 'friend-request' |
        'friend-accept' | 'friend-decline' | 'friend-remove' | 'friend-greet' | 'friend-send' | 'friend-collect' | 'friend-visit' | 'friend-pet' |
        'redeem-coupon' |
        'walk-state' | 'walk-start' | 'walk-return' | 'walk-thumbnail' | 'care-equipment' |
        'signup' | 'policies' | 'open-policy' |
        'basket-visit' | 'basket-collect' | 'basket-open' | 'gift-visit'
        | 'gift-collect'
        | 'shelter-intake-state'
        | 'adopt-shelter-intake'
        | 'board-posts'
        | 'board-post'
        | 'withdraw-account'
        | 'account-overview'
        | 'release-animal'
        | 'shelter-intakes'
        | 'animal-collection'
        | 'collection-animal-image'
        | 'animal-care'
        | 'name-animal'
        | 'care-item-image'
        | 'care-shop'
        | 'buy-care-item'
        | 'state'
        | 'login'
        | 'poll'
        | 'cancel'
        | 'farm-name'
        | 'logout'
        | 'floor'
        | 'tiles'
        | 'equip-tile'
        | 'decorations'
        | 'decoration-image'
        | 'inventory-image'
        | 'place-decoration'
        | 'move-decoration'
        | 'remove-decoration'
        | 'shelter-animals'
        | 'shelter-animal-image'
        | 'adopt-animal'
        | 'owned-animals'
        | 'owned-animal-image';
export type PolicyMetadata = {termsVersion: string; privacyVersion: string; registrationEnabled: boolean};
export type PollResult = { pending: boolean; profile?: Profile; signupRequired?: boolean; policies?: PolicyMetadata };
const base = ((import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api').replace(/\/$/, '') + '/client');
let token = sessionStorage.getItem('tiny-days-session');
let attempt: { id: string; verifier: string } | null = null;

async function request(route: string, body?: unknown, authorized = false) {
    let response: Response;
    try {
        response = await fetch(base + route, {
            method: body === undefined ? 'GET' : 'POST',
            credentials: 'omit',
            headers: {...(body === undefined ? {} : {'Content-Type': 'application/json'}), ...(authorized && token ? {Authorization: 'Bearer ' + token} : {})},
            body: body === undefined ? undefined : JSON.stringify(body),
            signal: AbortSignal.timeout(12000)
        });
    } catch {
        throw new Error('서버에 연결하지 못했어요. 잠시 후 다시 시도해주세요.');
    }
    if (!response.ok) {
        if (authorized && response.status === 401) {
            token = null;
            sessionStorage.removeItem('tiny-days-session');
            window.dispatchEvent(new Event('auth-expired'));
        }
        const data = await response.json().catch(() => ({}));
        throw Object.assign(new Error(data.message || '요청을 처리하지 못했어요. 다시 시도해주세요.'), {status: response.status});
    }
    return response.status === 204 ? null : response.json();
}

// The browser fallback is for local web development; desktop secrets stay in the main process.
async function webAuth(operation: AuthOperation, payload: Record<string, string>) {
    if (operation === 'friends') return request('/friends', undefined, true);
    if (operation === 'friend-status') return request('/friends/status', undefined, true);
    if (operation === 'friend-toys') return request('/friends/toys', undefined, true);
    if (operation === 'friend-news') return request('/friends/news', undefined, true);
    if (operation === 'friend-read') return request('/friends/news/read', {through: payload.through}, true);
    if (operation === 'friend-request') return request('/friends/requests', {code: payload.code}, true);
    if (operation === 'friend-collect') return request('/friends/gifts/' + encodeURIComponent(payload.id) + '/collect', {}, true);
    if (operation === 'friend-visit') return request('/friends/' + encodeURIComponent(payload.id) + '/farm', undefined, true);
    if (operation === 'friend-pet') return request('/friends/' + encodeURIComponent(payload.id) + '/animals/' + encodeURIComponent(payload.animalId) + '/pet', {}, true);
    if (['friend-accept', 'friend-decline', 'friend-remove', 'friend-greet', 'friend-send'].includes(operation)) {
        return request('/friends/' + encodeURIComponent(payload.id) + '/' + (operation === 'friend-send' ? 'gift' : operation.slice(7)),
            operation === 'friend-send' ? {itemId: payload.itemId, requestId: payload.requestId} : {}, true);
    }
    if (operation === 'redeem-coupon') return request('/me/coupons', {code: payload.code}, true);
    if (operation === 'open-policy') {
        if (!['privacy', 'terms', 'contact'].includes(payload.page)) throw new Error('문서를 확인해주세요.');
        const url = payload.page === 'contact' ? 'mailto:tiny.days.service@gmail.com' : base.replace(/\/api\/client$/, '/' + payload.page);
        window.open(url, '_blank', 'noopener,noreferrer');
        return null;
    }
    if (operation === 'policies') return request('/policies');
    if (operation === 'withdraw-account') {
        if (payload.confirmation !== '회원탈퇴') throw new Error('회원탈퇴를 정확히 입력해주세요.');
        await request('/me/withdraw', {confirmation: payload.confirmation}, true);
        token = null;
        attempt = null;
        sessionStorage.removeItem('tiny-days-session');
        return null;
    }
    if (operation === 'board-posts') return request('/posts?page=' + encodeURIComponent(payload.page || '0') + (payload.category ? '&category=' + encodeURIComponent(payload.category) : ''));
    if (operation === 'board-post') return request('/posts/' + encodeURIComponent(payload.id));
    if (operation === 'basket-visit') return request('/farm/baskets/visit', {}, true);
    if (operation === 'walk-state') return request('/farm/walks', undefined, true);
    if (operation === 'walk-thumbnail') return request('/farm/walks/places/' + encodeURIComponent(payload.id) + '/thumbnail', undefined, true);
    if (operation === 'walk-start') return request('/farm/walks', {id: payload.id, placeId: payload.placeId, requestId: payload.requestId}, true);
    if (operation === 'walk-return') return request('/farm/walks/return', {id: payload.id, endsAt: payload.endsAt}, true);
    if (operation === 'care-equipment') return request('/farm/animals/equipment', undefined, true);
    if (operation === 'basket-collect' || operation === 'basket-open') return request('/farm/baskets/' + encodeURIComponent(payload.id) + (operation === 'basket-open' ? '/open' : '/collect'), {}, true);
    if (operation === 'gift-visit') return request('/farm/gifts/visit', {}, true);
    if (operation === 'gift-collect') return request('/farm/gifts/' + encodeURIComponent(payload.id) + '/collect', {}, true);
    if (operation === 'account-overview') return request('/me/overview', undefined, true);
    if (operation === 'state') {
        if (!token) return {authenticated: false};
        const previous = token;
        try {
            const profile = await request('/me', undefined, true);
            return previous === token ? profile : {authenticated: false};
        } catch (error) {
            if ((error as { status?: number }).status === 401) return {authenticated: false};
            throw error;
        }
    }
    if (operation === 'login') {
        const popup = window.open('about:blank', '_blank');
        if (!popup) throw new Error('팝업 차단을 해제하고 다시 눌러주세요.');
        popup.opener = null;
        try {
            const bytes = crypto.getRandomValues(new Uint8Array(32));
            const verifier = btoa(String.fromCharCode(...bytes)).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
            const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
            const challenge = [...new Uint8Array(hash)].map(b => b.toString(16).padStart(2, '0')).join('');
            const data = await request('/login-attempts', {challenge});
            attempt = {id: data.attemptId, verifier};
            const target = new URL(base.replace(/\/api\/client$/, '/auth/desktop/start'));
            target.searchParams.set('attempt', data.attemptId);
            popup.location.href = target.href;
            return {pending: true};
        } catch (error) {
            popup.close();
            throw error;
        }
    }
    if (operation === 'poll' || operation === 'signup') {
        const current = attempt;
        if (!current && operation === 'signup') throw Object.assign(new Error('가입 시간이 만료되었어요. 다시 로그인해주세요.'), {status: 410});
        if (!current) return {pending: false};
        const result = await request('/login-attempts/' + current.id + (operation === 'signup' ? '/register' : '/exchange'), {
            verifier: current.verifier,
            ...(operation === 'signup' ? {termsVersion: payload.termsVersion, privacyVersion: payload.privacyVersion,
                termsAccepted: payload.termsAccepted === 'true', ageConfirmed: payload.ageConfirmed === 'true'} : {})
        });
        if (current !== attempt) return {pending: false};
        if (result.pending) return result;
        if (result.signupRequired) return {pending: false, signupRequired: true, policies: result.policies};
        if (typeof result.token !== 'string' || !/^[A-Za-z0-9_-]{43}$/.test(result.token)) throw new Error('로그인 결과를 확인하지 못했어요.');
        token = result.token;
        sessionStorage.setItem('tiny-days-session', token!);
        attempt = null;
        return {pending: false, profile: await request('/me', undefined, true)};
    }
    if (operation === 'animal-care') return request('/farm/animals/' + encodeURIComponent(payload.id) + '/' + encodeURIComponent(payload.action), {itemId: payload.itemId || null}, true);
    if (operation === 'name-animal') return request('/farm/animals/' + encodeURIComponent(payload.id) + '/name', {name: payload.name}, true);
    if (operation === 'care-item-image') return request('/farm/animals/shop/' + encodeURIComponent(payload.id) + '/image', undefined, true);
    if (operation === 'care-shop') return request('/farm/animals/shop', undefined, true);
    if (operation === 'buy-care-item') return request('/farm/animals/shop/buy', {
        itemId: payload.itemId,
        requestId: payload.requestId
    }, true);
    if (operation === 'release-animal') return request('/shelter/intakes', {
        id: payload.id,
        reason: payload.reason
    }, true);
    if (operation === 'shelter-intake-state') return request('/shelter/intakes/state', undefined, true);
    if (operation === 'adopt-shelter-intake') return request('/shelter/intakes/' + encodeURIComponent(payload.id) + '/adopt', {}, true);
    if (operation === 'shelter-intakes') return request('/shelter/intakes?page=' + encodeURIComponent(payload.page || '0'), undefined, true);
    if (operation === 'animal-collection') return request('/collection/animals', undefined, true);
    if (operation === 'collection-animal-image') return request('/collection/animals/' + encodeURIComponent(payload.id) + '/image', undefined, true);
    if (operation === 'owned-animals') return request('/farm/animals', undefined, true);
    if (operation === 'owned-animal-image') return request('/farm/animals/' + encodeURIComponent(payload.id) + '/image', undefined, true);
    if (operation === 'adopt-animal') return request('/shelter/animals/' + encodeURIComponent(payload.id) + '/adopt', {}, true);
    if (operation === 'shelter-animals') return request('/shelter/animals', undefined, true);
    if (operation === 'shelter-animal-image') return request('/shelter/animals/' + encodeURIComponent(payload.id) + '/image', undefined, true);
    if (operation === 'decorations') return request('/farm/decorations', undefined, true);
    if (operation === 'inventory-image') return request('/farm/inventory/' + encodeURIComponent(payload.id) + '/image', undefined, true);
    if (operation === 'decoration-image') return request('/farm/decorations/items/' + encodeURIComponent(payload.id) + '/image', undefined, true);
    if (operation === 'place-decoration') return request('/farm/decorations', {
        id: payload.id,
        itemId: payload.itemId,
        position: Number(payload.position)
    }, true);
    if (operation === 'move-decoration') return request('/farm/decorations/' + encodeURIComponent(payload.id) + '/move', {
        position: Number(payload.position),
        version: Number(payload.version)
    }, true);
    if (operation === 'remove-decoration') return request('/farm/decorations/' + encodeURIComponent(payload.id) + '/remove', {version: Number(payload.version)}, true);
    if (operation === 'floor') return request('/floor', undefined, true);
    if (operation === 'tiles') return request('/farm/tiles', undefined, true);
    if (operation === 'equip-tile') return request('/farm/tiles/' + encodeURIComponent(payload.id) + '/equip', {}, true);
    if (operation === 'farm-name') return request('/farm', {name: payload.name}, true);
    if (operation === 'cancel') {
        const current = attempt;
        attempt = null;
        if (current) await request('/login-attempts/' + current.id + '/cancel', {verifier: current.verifier}).catch(() => {});
        return null;
    }
    if (operation === 'logout') {
        try {
            if (token) await request('/logout', {}, true);
        } finally {
            token = null;
            attempt = null;
            sessionStorage.removeItem('tiny-days-session');
        }
        return null;
    }
}

export async function auth<T>(operation: AuthOperation, payload: Record<string, string> = {}): Promise<T> {
    if (!window.desktop) return webAuth(operation, payload);
    const result = await window.desktop.authRequest(operation, payload);
    if (!result.ok) throw Object.assign(new Error(result.message || '요청에 실패했습니다.'), {status: result.status});
    return result.data as T;
}
