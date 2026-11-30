import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import Dashboard from './Dashboard';
import { auth } from '../api/auth';
import type { Profile, PollResult } from '../api/auth';

function GoogleIcon() {
  return <svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true"><path fill="#4285F4" d="M21.6 12.23c0-.71-.06-1.39-.18-2.05H12v3.88h5.38a4.61 4.61 0 0 1-2 3.03v2.52h3.24c1.89-1.74 2.98-4.3 2.98-7.38Z"/><path fill="#34A853" d="M12 22c2.7 0 4.96-.9 6.62-2.39l-3.24-2.52c-.9.6-2.04.96-3.38.96-2.61 0-4.82-1.76-5.61-4.12H3.05v2.6A10 10 0 0 0 12 22Z"/><path fill="#FBBC05" d="M6.39 13.93a6 6 0 0 1 0-3.86v-2.6H3.05a10 10 0 0 0 0 9.06l3.34-2.6Z"/><path fill="#EA4335" d="M12 5.95c1.47 0 2.79.51 3.83 1.51l2.87-2.87A9.61 9.61 0 0 0 12 2a10 10 0 0 0-8.95 5.47l3.34 2.6A5.99 5.99 0 0 1 12 5.95Z"/></svg>;
}

export default function App() {
  const [profile, setProfile] = useState<Profile | null>(null);
  const [pending, setPending] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [farmName, setFarmName] = useState('');
  useEffect(() => {
    let disposed = false;
    const refresh = () => auth<Profile>('state').then(value => { if (!disposed) setProfile(value); }).catch(() => { if (!disposed) setProfile(current => current || {authenticated: false}); });
    refresh();
    const timer = window.setInterval(refresh, 60000);
    window.addEventListener('focus', refresh);
    return () => { disposed = true; clearInterval(timer); window.removeEventListener('focus', refresh); };
  }, []);
  useEffect(() => {
    if (!pending) return;
    let disposed = false, running = false;
    const timer = window.setInterval(async () => {
      if (running) return; running = true;
      try {
        const result = await auth<PollResult>('poll');
        if (!disposed && !result.pending) { setPending(false); if (result.profile) setProfile(result.profile); }
      } catch (error) { if (!disposed) { setPending(false); setError((error as Error).message); } }
      finally { running = false; }
    }, 1500);
    return () => { disposed = true; clearInterval(timer); };
  }, [pending]);
  async function login() {
    setError(''); setBusy(true);
    try { await auth('login'); setPending(true); }
    catch (error) { setError((error as Error).message); }
    finally { setBusy(false); }
  }
  async function logout() {
    try { await auth('logout'); } finally { setProfile({authenticated: false}); setPending(false); setFarmName(''); setError(''); }
  }
  async function createFarm(event: FormEvent) {
    event.preventDefault(); setError(''); setBusy(true);
    try { setProfile(await auth<Profile>('farm-name', {name: farmName.trim()})); }
    catch (error) { if ((error as {status?: number}).status === 401) setProfile({authenticated: false}); setError((error as Error).message); }
    finally { setBusy(false); }
  }
  if (profile?.authenticated && profile.farmName) return <Dashboard profile={profile} onLogout={() => { void logout().catch(() => {}); }} />;
  return <main className="auth-screen"><section className={'auth-content' + (profile?.authenticated ? ' onboarding' : '')}>
    <h1 className="auth-brand">Tiny Days</h1>
    {profile === null ? <span className="sr-only" role="status">로그인 상태 확인 중</span> : profile.authenticated ? <>
      <h2>농장에 이름을 지어주세요</h2>
      <form onSubmit={createFarm}>
        <label className="sr-only" htmlFor="farmName">농장 이름</label>
        <input id="farmName" name="farmName" value={farmName} onChange={event => setFarmName(event.target.value)} maxLength={20} placeholder="농장 이름" autoComplete="off" required autoFocus disabled={busy} />
        <small>1~20자로 입력해주세요.</small>
        <button className="primary" type="submit" disabled={busy || !farmName.trim()}>{busy ? '저장 중…' : '농장 시작하기'}</button>
      </form><button className="text-button" onClick={() => { void logout().catch(() => {}); }} disabled={busy}>로그아웃</button>
    </> : <>
      <button className="google-login" onClick={login} disabled={busy || pending}><GoogleIcon /><span>{busy ? '로그인 준비 중…' : pending ? 'Google에서 로그인 중…' : 'Google 로그인'}</span></button>
      {pending && <div className="auth-pending"><p role="status">브라우저에서 로그인한 뒤 돌아와주세요.</p><button className="text-button" onClick={() => { setPending(false); void auth('cancel').catch(() => {}); }}>취소</button></div>}
    </>}
    {error && <p className="auth-error" role="alert">{error}</p>}
  </section></main>;
}
