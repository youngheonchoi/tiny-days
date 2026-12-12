const fs = require('node:fs');
const path = require('node:path');
const {randomBytes, createHash} = require('node:crypto');

async function createClientAuth({
                                    directory,
                                    safeStorage,
                                    openExternal,
                                    onProfile,
                                    baseURL = process.env.TINY_DAYS_API_BASE_URL || 'http://localhost:8080/api/client',
                                    request = fetch
                                }) {
    const base = new URL(baseURL.replace(/\/$/, '') + '/');
    if (base.protocol !== 'https:' && !(base.protocol === 'http:' && ['localhost', '127.0.0.1', '[::1]'].includes(base.hostname))) throw new Error('API must use HTTPS or localhost');
    if (!base.pathname.endsWith('/api/client/') || base.username || base.password || base.search || base.hash) throw new Error('Invalid client API URL');
    const file = path.join(directory, 'client-session.enc');
    let token = null, pending = null, profile = {authenticated: false};
    try {
        if (await safeStorage.isAsyncEncryptionAvailable() && fs.existsSync(file)) token = (await safeStorage.decryptStringAsync(fs.readFileSync(file))).result;
    } catch { /* An unreadable session requires a fresh login. */
    }

    function changed(value) {
        profile = value;
        onProfile?.(value);
        return value;
    }

    async function persist() {
        const current = token;
        try {
            if (current && await safeStorage.isAsyncEncryptionAvailable()) {
                const encrypted = await safeStorage.encryptStringAsync(current);
                if (current !== token) return;
                fs.mkdirSync(directory, {recursive: true});
                fs.writeFileSync(file + '.tmp', encrypted);
                fs.renameSync(file + '.tmp', file);
            } else if (current === token && fs.existsSync(file)) fs.unlinkSync(file);
        } catch {
            console.warn('로그인 상태를 저장하지 못했습니다. 다음 실행 시 다시 로그인해주세요.');
        }
    }

    async function clear() {
        token = null;
        pending = null;
        changed({authenticated: false});
        await persist();
    }

    async function api(route, body, authorized = false) {
        let response;
        try {
            response = await request(new URL(route, base), {
                method: body === undefined ? 'GET' : 'POST',
                redirect: 'error',
                headers: {...(body === undefined ? {} : {'Content-Type': 'application/json'}), ...(authorized && token ? {Authorization: 'Bearer ' + token} : {})},
                body: body === undefined ? undefined : JSON.stringify(body),
                signal: AbortSignal.timeout(12000)
            });
        } catch {
            throw Object.assign(new Error('서버에 연결하지 못했어요. 잠시 후 다시 시도해주세요.'), {status: 0});
        }
        if (!response.ok) {
            let message = '요청을 처리하지 못했어요. 다시 시도해주세요.';
            try {
                const data = await response.json();
                if (typeof data.message === 'string') message = data.message;
            } catch {
            }
            if (authorized && response.status === 401) await clear();
            throw Object.assign(new Error(message), {status: response.status});
        }
        return response.status === 204 ? null : response.json();
    }

    async function state() {
        if (!token) return changed({authenticated: false});
        const previous = token;
        try {
            const value = await api('me', undefined, true);
            return previous === token ? changed(value) : profile;
        } catch (error) {
            if (error.status === 401) return profile;
            throw error;
        }
    }

    async function handle(operation, payload = {}) {
        if (operation.startsWith('friend-') || operation === 'friends') {
            const {friendRoute} = require('./friend-routes.cjs');
            const route = friendRoute(operation, payload);
            const result = await api(route.path, route.body, true);
            if (['friend-greet', 'friend-pet', 'friend-collect'].includes(operation)) await state().catch(() => {});
            return result;
        }
        if (operation === 'redeem-coupon') {
            if (typeof payload.code !== 'string' || !/^[A-Za-z0-9_-]{4,40}$/.test(payload.code.trim()))
                throw new Error('쿠폰번호는 영문·숫자·밑줄·하이픈 4~40자로 입력해주세요.');
            const receipt = await api('me/coupons', {code: payload.code.trim()}, true);
            await state().catch(() => {});
            return receipt;
        }
        if (operation === 'open-policy') {
            if (!['privacy', 'terms', 'contact'].includes(payload.page)) throw new Error('문서를 확인해주세요.');
            const url = payload.page === 'contact' ? 'mailto:tiny.days.service@gmail.com' : new URL(base.pathname.replace(/api\/client\/$/, payload.page), base.origin).href;
            await openExternal(url);
            return null;
        }
        if (operation === 'policies') return api('policies');
        if (operation === 'withdraw-account') {
            if (payload.confirmation !== '회원탈퇴') throw new Error('회원탈퇴를 정확히 입력해주세요.');
            await api('me/withdraw', {confirmation: payload.confirmation}, true);
            await clear();
            return null;
        }
        if (operation === 'board-posts') {
            if (!/^\d{1,6}$/.test(payload.page || '0')) throw new Error('페이지를 확인해주세요.');
            if (payload.category && !['NOTICE', 'EVENT', 'UPDATE', 'GENERAL'].includes(payload.category)) throw new Error('게시판 종류를 확인해주세요.');
            return api('posts?page=' + (payload.page || '0') + (payload.category ? '&category=' + payload.category : ''));
        }
        if (operation === 'board-post') {
            if (typeof payload.id !== 'string' || !/^[a-f0-9-]{36}$/i.test(payload.id)) throw new Error('게시물을 확인해주세요.');
            return api('posts/' + payload.id);
        }
        if (operation === 'basket-visit') return api('farm/baskets/visit', {}, true);
        if (operation === 'walk-state') return api('farm/walks', undefined, true);
        if (operation === 'walk-thumbnail') {
            if (typeof payload.id !== 'string' || !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(payload.id)) throw new Error('산책 장소를 확인해주세요.');
            return api('farm/walks/places/' + payload.id + '/thumbnail', undefined, true);
        }
        if (operation === 'walk-return') {
            if (typeof payload.id !== 'string' || !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(payload.id)
                || typeof payload.endsAt !== 'string' || !Number.isFinite(Date.parse(payload.endsAt))) throw new Error('돌아올 동물을 선택해주세요.');
            return api('farm/walks/return', {id: payload.id, endsAt: payload.endsAt}, true);
        }
        if (operation === 'care-equipment') return api('farm/animals/equipment', undefined, true);
        if (operation === 'walk-start') {
            const uuid = value => typeof value === 'string' && /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value);
            if (!uuid(payload.id) || !uuid(payload.placeId) || !uuid(payload.requestId)) throw new Error('산책할 동물과 장소를 선택해주세요.');
            return api('farm/walks', {id: payload.id, placeId: payload.placeId, requestId: payload.requestId}, true);
        }
        if (operation === 'basket-collect' || operation === 'basket-open') {
            const uuid = value => typeof value === 'string' && /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value);
            if (!uuid(payload.id)) throw new Error('올바른 바구니를 선택해주세요.');
            return api('farm/baskets/' + payload.id + (operation === 'basket-open' ? '/open' : '/collect'), {}, true);
        }
        if (operation === 'gift-visit') return api('farm/gifts/visit', {}, true);
        if (operation === 'gift-collect') {
            if (typeof payload.id !== 'string' || !/^[a-f0-9-]{36}$/i.test(payload.id)) throw new Error('선물을 확인해주세요.');
            const value = await api('farm/gifts/' + payload.id + '/collect', {}, true);
            await state().catch(() => {
            });
            return value;
        }
        if (operation === 'account-overview') return api('me/overview', undefined, true);
        if (operation === 'state') return state();
        if (operation === 'login') {
            const verifier = randomBytes(32).toString('base64url');
            const challenge = createHash('sha256').update(verifier).digest('hex');
            const attempt = await api('login-attempts', {challenge});
            if (!/^[a-f0-9-]{36}$/.test(attempt.attemptId)) throw new Error('로그인을 시작하지 못했어요.');
            pending = {id: attempt.attemptId, verifier};
            const url = new URL(base.pathname.replace(/api\/client\/$/, 'auth/desktop/start'), base.origin);
            url.searchParams.set('attempt', attempt.attemptId);
            try {
                await openExternal(url.toString());
            } catch {
                pending = null;
                throw new Error('기본 브라우저를 열지 못했어요.');
            }
            return {pending: true};
        }
        if (operation === 'poll' || operation === 'signup') {
            const attempt = pending;
            if (!attempt && operation === 'signup') throw Object.assign(new Error('가입 시간이 만료되었어요. 다시 로그인해주세요.'), {status: 410});
            if (!attempt) return {pending: false};
            let result;
            try {
                result = await api('login-attempts/' + attempt.id + (operation === 'signup' ? '/register' : '/exchange'), {
                    verifier: attempt.verifier,
                    ...(operation === 'signup' ? {termsVersion: payload.termsVersion, privacyVersion: payload.privacyVersion,
                        termsAccepted: payload.termsAccepted === 'true', ageConfirmed: payload.ageConfirmed === 'true'} : {})
                });
            } catch (error) {
                if (pending === attempt && (operation !== 'signup' || [401, 403, 410].includes(error.status))) pending = null;
                throw error;
            }
            if (pending !== attempt) return {pending: false};
            if (result.pending) return result;
            if (result.signupRequired) return {pending: false, signupRequired: true, policies: result.policies};
            if (typeof result.token !== 'string' || !/^[A-Za-z0-9_-]{43}$/.test(result.token)) throw new Error('로그인 결과를 확인하지 못했어요.');
            token = result.token;
            pending = null;
            await persist();
            return {pending: false, profile: await state()};
        }
        const decorationOperations = ['decorations', 'decoration-image', 'inventory-image', 'place-decoration', 'move-decoration', 'remove-decoration'];
        if (decorationOperations.includes(operation)) {
            const uuid = value => typeof value === 'string' && /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value);
            if (operation === 'decorations') return api('farm/decorations', undefined, true);
            if (!uuid(payload.id)) throw new Error('Invalid decoration ID');
            if (operation === 'inventory-image') return api('farm/inventory/' + payload.id + '/image', undefined, true);
            if (operation === 'decoration-image') return api('farm/decorations/items/' + payload.id + '/image', undefined, true);
            if (operation === 'place-decoration' || operation === 'move-decoration') {
                if (typeof payload.position !== 'string' || !payload.position.trim() || !Number.isFinite(Number(payload.position)) || Number(payload.position) < 0 || Number(payload.position) > 1) throw new Error('Invalid position');
            }
            if (operation === 'place-decoration') {
                if (!uuid(payload.itemId)) throw new Error('Invalid item ID');
                return api('farm/decorations', {
                    id: payload.id,
                    itemId: payload.itemId,
                    position: Number(payload.position)
                }, true);
            }
            if (typeof payload.version !== 'string' || !/^\d+$/.test(payload.version) || !Number.isSafeInteger(Number(payload.version))) throw new Error('Invalid placement version');
            if (operation === 'move-decoration') return api('farm/decorations/' + payload.id + '/move', {
                position: Number(payload.position),
                version: Number(payload.version)
            }, true);
            return api('farm/decorations/' + payload.id + '/remove', {version: Number(payload.version)}, true);
        }
        if (['animal-care', 'care-item-image', 'care-shop', 'buy-care-item'].includes(operation)) {
            const uuid = value => typeof value === 'string' && /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(value);
            if (operation === 'care-shop') return api('farm/animals/shop', undefined, true);
            if (operation === 'care-item-image') {
                if (!uuid(payload.id)) throw new Error('Invalid item ID');
                return api('farm/animals/shop/' + payload.id + '/image', undefined, true);
            }
            if (operation === 'buy-care-item') {
                if (!uuid(payload.itemId) || !uuid(payload.requestId)) throw new Error('Invalid purchase');
                return api('farm/animals/shop/buy', {itemId: payload.itemId, requestId: payload.requestId}, true);
            }
            if (!uuid(payload.id) || !['feed', 'pet', 'heal', 'toy', 'grow'].includes(payload.action) || (payload.itemId && !uuid(payload.itemId))) throw new Error('Invalid care action');
            return api('farm/animals/' + payload.id + '/' + payload.action, {itemId: payload.itemId || null}, true);
        }
        if (operation === 'shelter-animals') return api('shelter/animals', undefined, true);
        if (operation === 'shelter-intake-state') return api('shelter/intakes/state', undefined, true);
        if (operation === 'adopt-shelter-intake') {
            if (typeof payload.id !== 'string' || !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(payload.id)) throw new Error('동물을 확인해주세요.');
            return api('shelter/intakes/' + payload.id + '/adopt', {}, true);
        }
        if (operation === 'shelter-intakes') {
            const page = payload.page || '0';
            if (!/^\d{1,6}$/.test(page)) throw new Error('Invalid page');
            return api('shelter/intakes?page=' + page, undefined, true);
        }
        if (operation === 'release-animal') {
            if (typeof payload.id !== 'string' || !/^[a-f0-9-]{36}$/i.test(payload.id) || typeof payload.reason !== 'string' || !payload.reason.trim() || payload.reason.length > 50) throw new Error('사유는 1~50자로 입력해주세요.');
            return api('shelter/intakes', {id: payload.id, reason: payload.reason}, true);
        }
        if (operation === 'animal-collection') return api('collection/animals', undefined, true);
        if (operation === 'collection-animal-image') {
            if (typeof payload.id !== 'string' || !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(payload.id)) throw new Error('Invalid animal ID');
            return api('collection/animals/' + payload.id + '/image', undefined, true);
        }
        if (operation === 'owned-animals') return api('farm/animals', undefined, true);
        if (['shelter-animal-image', 'owned-animal-image', 'adopt-animal', 'name-animal'].includes(operation)) {
            if (typeof payload.id !== 'string' || !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(payload.id)) throw new Error('Invalid animal ID');
            if (operation === 'owned-animal-image') return api('farm/animals/' + payload.id + '/image', undefined, true);
            if (operation === 'adopt-animal') return api('shelter/animals/' + payload.id + '/adopt', {}, true);
            if (operation === 'name-animal') {
                const name = typeof payload.name === 'string' ? payload.name.trim() : '';
                if (!name || name.length > 10) throw new Error('동물 이름은 1~10자로 입력해주세요.');
                return api('farm/animals/' + payload.id + '/name', {name}, true);
            }
            return api('shelter/animals/' + payload.id + '/image', undefined, true);
        }
        if (operation === 'floor') return api('floor', undefined, true);
        if (operation === 'tiles') return api('farm/tiles', undefined, true);
        if (operation === 'equip-tile') {
            if (typeof payload.id !== 'string' || !/^[a-f0-9-]{36}$/.test(payload.id)) throw new Error('타일을 확인해주세요.');
            return api('farm/tiles/' + payload.id + '/equip', {}, true);
        }
        if (operation === 'cancel') {
            const attempt = pending;
            pending = null;
            if (attempt) await api('login-attempts/' + attempt.id + '/cancel', {verifier: attempt.verifier}).catch(() => {});
            return null;
        }
        if (operation === 'farm-name') {
            if (typeof payload.name !== 'string' || !payload.name.trim() || payload.name.trim().length > 10) throw new Error('농장 이름은 1~10자로 입력해주세요.');
            return changed(await api('farm', {name: payload.name}, true));
        }
        if (operation === 'logout') {
            const previous = token;
            try {
                if (previous) await api('logout', {}, true);
            } finally {
                await clear();
            }
            return null;
        }
        throw new Error('지원하지 않는 요청입니다.');
    }

    return {handle, state, getProfile: () => profile};
}

module.exports = {createClientAuth};
