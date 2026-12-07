import {useEffect, useRef, useState} from 'react';
import type {FormEvent} from 'react';
import Dashboard from './Dashboard';
import GoogleIcon from './GoogleIcon';
import {auth} from '../api/auth';
import type {Profile, PollResult} from '../api/auth';


export default function App() {
    const [profile, setProfile] = useState<Profile | null>(null);
    const profileRef = useRef(profile);
    profileRef.current = profile;
    const dialogRef = useRef<HTMLDialogElement>(null);
    const loginAttempt = useRef(0);
    const authRevision = useRef(0);
    const [loginOpen, setLoginOpen] = useState(false);
    const [farmSetupOpen, setFarmSetupOpen] = useState(false);
    const [pending, setPending] = useState(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [farmName, setFarmName] = useState('');
    useEffect(() => {
        let disposed = false;
        let refreshing = false;
        const refresh = () => {
            if (refreshing) return;
            refreshing = true;
            const revision = authRevision.current;
            return auth<Profile>('state').then(value => {
                if (!disposed && revision === authRevision.current) setProfile(value);
            }).catch(() => {
                if (!disposed && revision === authRevision.current) setProfile(current => current || {authenticated: false});
            }).finally(() => {
                refreshing = false;
            });
        };
        const receiveProfile = (value: Profile) => {
            if (disposed) return;
            if (!value.authenticated && profileRef.current?.authenticated) {
                authRevision.current++;
                loginAttempt.current++;
                setPending(false);
                setFarmName('');
            }
            profileRef.current = value;
            setProfile(value);
        };
        const expired = () => receiveProfile({authenticated: false});
        const unsubscribeProfile = window.desktop?.onProfileChanged(receiveProfile);
        refresh();
        window.addEventListener('focus', refresh);
        window.addEventListener('online', refresh);
        window.addEventListener('profile-refresh', refresh);
        window.addEventListener('auth-expired', expired);
        window.addEventListener('care-changed', refresh);
        const unsubscribe = window.desktop?.onInventoryChanged(refresh);
        return () => {
            disposed = true;
            window.removeEventListener('focus', refresh);
            window.removeEventListener('online', refresh);
            window.removeEventListener('profile-refresh', refresh);
            window.removeEventListener('auth-expired', expired);
            window.removeEventListener('care-changed', refresh);
            unsubscribe?.();
            unsubscribeProfile?.();
        };
    }, []);
    useEffect(() => {
        if (!pending) return;
        let disposed = false, running = false;
        const timer = window.setInterval(async () => {
            if (running) return;
            running = true;
            const attempt = loginAttempt.current;
            try {
                const result = await auth<PollResult>('poll');
                if (!disposed && attempt === loginAttempt.current && !result.pending) {
                    setPending(false);
                    if (result.profile) setProfile(result.profile);
                }
            } catch (error) {
                if (!disposed && attempt === loginAttempt.current) {
                    setPending(false);
                    setError((error as Error).message);
                }
            } finally {
                running = false;
            }
        }, 1500);
        return () => {
            disposed = true;
            clearInterval(timer);
        };
    }, [pending]);
    const needsFarmName = Boolean(farmSetupOpen && profile?.authenticated && !profile.farmName);
    useEffect(() => {
        if (profile?.authenticated) setLoginOpen(false);
        if (!profile?.authenticated || profile.farmName) setFarmSetupOpen(false);
    }, [profile]);
    useEffect(() => {
        const dialog = dialogRef.current;
        if (loginOpen || needsFarmName) {
            if (!dialog?.open) dialog?.showModal();
        } else {
            dialog?.close();
        }
    }, [loginOpen, needsFarmName]);

    function closeLogin() {
        setLoginOpen(false);
        setFarmSetupOpen(false);
        setError('');
    }

    async function login() {
        loginAttempt.current += 1;
        setPending(false);
        setError('');
        setBusy(true);
        try {
            await auth('login');
            setPending(true);
        } catch (error) {
            setError((error as Error).message);
        } finally {
            setBusy(false);
        }
    }

    async function logout() {
        try {
            await auth('logout');
        } finally {
            setProfile({authenticated: false});
            setPending(false);
            setFarmName('');
            setError('');
            setLoginOpen(false);
        }
    }

    async function createFarm(event: FormEvent) {
        event.preventDefault();
        setError('');
        setBusy(true);
        try {
            setProfile(await auth<Profile>('farm-name', {name: farmName.trim()}));
        } catch (error) {
            if ((error as { status?: number }).status === 401) setProfile({authenticated: false});
            setError((error as Error).message);
        } finally {
            setBusy(false);
        }
    }

    return <>
        <Dashboard onWithdrawn={() => {
            authRevision.current++;
            loginAttempt.current++;
            setProfile({authenticated: false});
            setPending(false);
            setFarmName('');
            setError('');
            setLoginOpen(false);
            setFarmSetupOpen(false);
        }} profile={profile} onLogin={() => {
            void login();
        }} onRequireLogin={() => setLoginOpen(true)} onRequireFarm={() => {
            setError('');
            setFarmSetupOpen(true);
        }} loginDisabled={busy} onLogout={() => {
            void logout().catch(() => {
            });
        }} loginFeedback={!loginOpen && <>
            {error && <p className="auth-error" role="alert">{error}</p>}
        </>}/>
        <dialog ref={dialogRef} className="auth-dialog" aria-label={needsFarmName ? '농장 이름 설정' : '로그인 안내'}
                onCancel={event => {
                    event.preventDefault();
                    if (!busy) closeLogin();
                }}>
            <button className="auth-close text-button" aria-label="모달 닫기" onClick={closeLogin} disabled={busy}>×
            </button>
            <section className={'auth-content' + (profile?.authenticated ? ' onboarding' : '')}>
                {profile === null ?
                        <span className="sr-only" role="status">로그인 상태 확인 중</span> : profile.authenticated ? <>
                            <h2>농장 이름을 지어주세요</h2>
                            <form onSubmit={createFarm}>
                                <label className="sr-only" htmlFor="farmName">농장 이름</label>
                                <div className="farm-name-field">
                                    <input id="farmName" name="farmName" value={farmName}
                                           onChange={event => setFarmName(event.target.value)} maxLength={10}
                                           placeholder="농장 이름" autoComplete="off" required autoFocus disabled={busy}/>
                                    <span>농장</span>
                                </div>
                                <small>1~10자로 입력해주세요.</small>
                                <button className="primary" type="submit"
                                        disabled={busy || !farmName.trim()}>{busy ? '저장 중…' : '시작하기'}</button>
                            </form>
                        </> : <>
                            <p className="login-description">다른 메뉴를 이용하려면 로그인해주세요.</p>
                            <button className="google-login" onClick={login} disabled={busy}>
                                <GoogleIcon/><span>{busy ? '로그인 준비 중…' : 'Google 로그인'}</span></button>
                        </>}
                {error && <p className="auth-error" role="alert">{error}</p>}
            </section>
        </dialog>
    </>;
}
