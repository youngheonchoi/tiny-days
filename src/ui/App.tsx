import Toast from './Toast';
import {useEffect, useRef, useState} from 'react';
import type {FormEvent} from 'react';
import Dashboard from './Dashboard';
import GoogleIcon from './GoogleIcon';
import LegalLinks from './LegalLinks';
import {auth} from '../api/auth';
import type {Profile, PollResult, PolicyMetadata} from '../api/auth';


export default function App() {
    const [profile, setProfile] = useState<Profile | null>(null);
    const profileRef = useRef(profile);
    profileRef.current = profile;
    const dialogRef = useRef<HTMLDialogElement>(null);
    const loginAttempt = useRef(0);
    const authRevision = useRef(0);
    const [loginOpen, setLoginOpen] = useState(false);
    const [farmSetupOpen, setFarmSetupOpen] = useState(false);
    const [farmIntroOpen, setFarmIntroOpen] = useState(false);
    const [pending, setPending] = useState(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const [farmName, setFarmName] = useState('');
    const [signup, setSignup] = useState<PolicyMetadata | null>(null);
    const [termsAccepted, setTermsAccepted] = useState(false);
    const [ageConfirmed, setAgeConfirmed] = useState(false);
    const signupLock = useRef(false);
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
                    if (result.signupRequired && result.policies) {
                        setSignup(result.policies);
                        setTermsAccepted(false);
                        setAgeConfirmed(false);
                        setLoginOpen(true);
                    }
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
        if (profile?.authenticated) {
            setLoginOpen(false);
            setFarmSetupOpen(!profile.farmName);
        } else {
            setFarmSetupOpen(false);
            setFarmIntroOpen(false);
        }
    }, [profile?.authenticated, profile?.farmName]);
    useEffect(() => {
        const dialog = dialogRef.current;
        if (loginOpen || needsFarmName || farmIntroOpen) {
            if (!dialog?.open) dialog?.showModal();
        } else {
            dialog?.close();
        }
    }, [loginOpen, needsFarmName, farmIntroOpen]);

    function closeLogin() {
        loginAttempt.current++;
        setPending(false);
        setSignup(null);
        void auth('cancel').catch(() => {});
        setLoginOpen(false);
        setFarmSetupOpen(false);
        setFarmIntroOpen(false);
        setError('');
    }

    async function login() {
        setSignup(null);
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

    async function completeSignup(event: FormEvent) {
        event.preventDefault();
        if (signupLock.current || !signup || !termsAccepted || !ageConfirmed) return;
        signupLock.current = true;
        setBusy(true);
        setError('');
        try {
            const result = await auth<PollResult>('signup', {termsVersion: signup.termsVersion, privacyVersion: signup.privacyVersion,
                termsAccepted: String(termsAccepted), ageConfirmed: String(ageConfirmed)});
            if (result.profile) { setProfile(result.profile); setSignup(null); setFarmSetupOpen(true); }
        } catch (error) {
            if ([401, 403, 409, 410].includes((error as {status?: number}).status || 0)) {
                setSignup(null);
                void auth('cancel').catch(() => {});
            }
            setError((error as Error).message);
        } finally { signupLock.current = false; setBusy(false); }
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
            setFarmIntroOpen(true);
        } catch (error) {
            if ((error as { status?: number }).status === 401) setProfile({authenticated: false});
            setError((error as Error).message);
        } finally {
            setBusy(false);
        }
    }

    async function openNewFarm() {
        if (busy) return;
        setBusy(true);
        setError('');
        try {
            if (window.desktop) await window.desktop.openFarm();
            else {
                const farmWindow = window.open('/?view=farm', '_blank');
                if (!farmWindow) throw new Error('팝업 차단을 해제하고 농장을 열어주세요.');
                farmWindow.opener = null;
            }
            setFarmIntroOpen(false);
        } catch (error) {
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
        }} loginFeedback={!loginOpen && !needsFarmName && !farmIntroOpen && <>
            <Toast message={error}/>
        </>}/>
        <dialog ref={dialogRef} className="auth-dialog" aria-label={farmIntroOpen ? '첫 바구니 안내' : needsFarmName ? '농장 이름 설정' : signup ? '가입 안내' : '로그인 안내'}
                onCancel={event => {
                    event.preventDefault();
                    if (!busy) closeLogin();
                }}>
            <button className="auth-close text-button" aria-label="모달 닫기" onClick={closeLogin} disabled={busy}>×
            </button>
            <section className={'auth-content' + (profile?.authenticated ? ' onboarding' : '')}>
                {profile === null ?
                        <span className="sr-only" role="status">로그인 상태 확인 중</span> : profile.authenticated && farmIntroOpen ? <>
                            <h2>농장이 준비됐어요!</h2>
                            <p>농장을 열고 바닥에 놓인 동물 바구니를 눌러 받아주세요.</p>
                            <p>받은 바구니는 "내 동물" 메뉴에서 확인할 수 있어요.</p>
                            <button className="primary" onClick={() => void openNewFarm()} disabled={busy}>{busy ? '여는 중…' : '농장 열기'}</button>
                        </> : profile.authenticated ? <>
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
                        </> : signup ? <>
                            <h2>Tiny Days 가입</h2>
                            <p>이용약관과 개인정보처리방침을 확인해주세요.</p>
                            <LegalLinks showContact={false}/>
                            <form className="signup-form" onSubmit={completeSignup}>
                                <label><input type="checkbox" checked={termsAccepted} disabled={busy} onChange={e => setTermsAccepted(e.target.checked)}/>이용약관에 동의합니다 (필수)</label>
                                <label><input type="checkbox" checked={ageConfirmed} disabled={busy} onChange={e => setAgeConfirmed(e.target.checked)}/>만 14세 이상입니다 (필수)</label>
                                <p>개인정보처리방침에서 계정·게임 기록의 처리 내용을 확인할 수 있습니다.</p>
                                <button className="primary" type="submit" disabled={busy || !termsAccepted || !ageConfirmed}>{busy ? '가입 중…' : '동의하고 가입하기'}</button>
                            </form>
                        </> : <>
                            <p className="login-description">다른 메뉴를 이용하려면 로그인해주세요.</p>
                            <button className="google-login" onClick={login} disabled={busy}>
                                <GoogleIcon/><span>{busy ? '로그인 준비 중…' : 'Google 로그인'}</span></button>
                        </>}
                <Toast message={loginOpen || needsFarmName || farmIntroOpen ? error : ''}/>
            </section>
        </dialog>
    </>;
}
