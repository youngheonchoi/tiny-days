export type Profile = { authenticated: boolean; nickname?: string; farmName?: string | null };
export type AuthOperation = 'state' | 'login' | 'poll' | 'cancel' | 'farm-name' | 'logout';
export type PollResult = { pending: boolean; profile?: Profile };
const base = ((import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api').replace(/\/$/, '') + '/client');
let token = sessionStorage.getItem('tiny-days-session');
let attempt: { id: string; verifier: string } | null = null;
async function request(route: string, body?: unknown, authorized = false) {
  let response: Response;
  try { response = await fetch(base + route, {method: body === undefined ? 'GET' : 'POST', credentials: 'omit', headers: {...(body === undefined ? {} : {'Content-Type': 'application/json'}), ...(authorized && token ? {Authorization: 'Bearer ' + token} : {})}, body: body === undefined ? undefined : JSON.stringify(body), signal: AbortSignal.timeout(12000)}); }
  catch { throw new Error('서버에 연결하지 못했어요. 잠시 후 다시 시도해주세요.'); }
  if (!response.ok) {
    if (authorized && response.status === 401) { token = null; sessionStorage.removeItem('tiny-days-session'); }
    const data = await response.json().catch(() => ({}));
    throw Object.assign(new Error(data.message || '요청을 처리하지 못했어요. 다시 시도해주세요.'), {status: response.status});
  }
  return response.status === 204 ? null : response.json();
}
// The browser fallback is for local web development; desktop secrets stay in the main process.
async function webAuth(operation: AuthOperation, payload: Record<string, string>) {
  if (operation === 'state') { if (!token) return {authenticated: false}; const previous = token; try { const profile = await request('/me', undefined, true); return previous === token ? profile : {authenticated: false}; } catch (error) { if ((error as {status?: number}).status === 401) return {authenticated: false}; throw error; } }
  if (operation === 'login') {
    const popup = window.open('about:blank', '_blank');
    if (!popup) throw new Error('팝업 차단을 해제하고 다시 눌러주세요.');
    popup.opener = null;
    try {
      const bytes = crypto.getRandomValues(new Uint8Array(32));
      const verifier = btoa(String.fromCharCode(...bytes)).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
      const hash = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
      const challenge = [...new Uint8Array(hash)].map(b => b.toString(16).padStart(2,'0')).join('');
      const data = await request('/login-attempts', {challenge});
      attempt = {id: data.attemptId, verifier};
      const target = new URL(base.replace(/\/api\/client$/, '/auth/desktop/start'));
      target.searchParams.set('attempt', data.attemptId); popup.location.href = target.href;
      return {pending: true};
    } catch (error) { popup.close(); throw error; }
  }
  if (operation === 'poll') {
    const current = attempt; if (!current) return {pending: false};
    const result = await request('/login-attempts/' + current.id + '/exchange', {verifier: current.verifier});
    if (current !== attempt) return {pending: false};
    if (result.pending) return result;
    token = result.token; sessionStorage.setItem('tiny-days-session', token!); attempt = null;
    return {pending: false, profile: await request('/me', undefined, true)};
  }
  if (operation === 'farm-name') return request('/farm', {name: payload.name}, true);
  if (operation === 'cancel') { attempt = null; return null; }
  if (operation === 'logout') { try { if (token) await request('/logout', {}, true); } finally { token = null; attempt = null; sessionStorage.removeItem('tiny-days-session'); } return null; }
}
export async function auth<T>(operation: AuthOperation, payload: Record<string, string> = {}): Promise<T> {
  if (!window.desktop) return webAuth(operation, payload);
  const result = await window.desktop.authRequest(operation, payload);
  if (!result.ok) throw Object.assign(new Error(result.message || '요청에 실패했습니다.'), {status: result.status});
  return result.data as T;
}
