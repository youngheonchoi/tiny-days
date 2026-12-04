import {useEffect, useState} from 'react';
import type {ReactNode} from 'react';
import type {Profile} from '../api/auth';
import GoogleIcon from './GoogleIcon';
import FarmTileInventory from './FarmTileInventory';
import AnimalShelter from './AnimalShelter';
import OwnedAnimals from './OwnedAnimals';
import AnimalCollection from './AnimalCollection';
import ShelterRefreshCountdown from './ShelterRefreshCountdown';
import logo from '../assets/tiny-days-logo.png';
import morningBanner from '../assets/morning.png';
import sunsetBanner from '../assets/sunset.png';
import nightBanner from '../assets/night.png';
import rainBanner from '../assets/rain.png';
import snowBanner from '../assets/snow.png';
import FarmGradeIcon from './FarmGradeIcon';
import {apiRequest} from '../api/client';
import WindowOpacity from './WindowOpacity';
import CareShop from './CareShop';
import DashboardBoard from './DashboardBoard';
import AnimalStatusSummary from './AnimalStatusSummary';
import AccountOverview from './AccountOverview';
import MenuTitle from './MenuTitle';

type Weather = { mode: 'none' | 'rain' | 'snow'; observedAt: string | null; nextRefreshAt: string };

const seoulHour = new Intl.DateTimeFormat('en-US', {timeZone: 'Asia/Seoul', hour: 'numeric', hourCycle: 'h23'});

function bannerForTime() {
    const hour = Number(seoulHour.format(new Date()));
    if (hour >= 6 && hour < 16) return morningBanner;
    if (hour >= 16 && hour < 19) return sunsetBanner;
    return nightBanner;
}

const menus = ['대시보드', '내 동물', '동물 보호소', '동물병원', '상점', '가방', '도감'] as const;
export default function Dashboard({
                                      profile,
                                      onWithdrawn,
                                      onLogout,
                                      onLogin,
                                      onRequireLogin,
                                      onRequireFarm,
                                      loginDisabled,
                                      loginFeedback
                                  }: {
    profile: Profile | null;
    onWithdrawn: () => void;
    onLogout: () => void;
    onLogin: () => void;
    onRequireLogin: () => void;
    onRequireFarm: () => void;
    loginDisabled: boolean;
    loginFeedback: ReactNode
}) {
    const [selectedMenu, setMenu] = useState<string>('대시보드');
    const [pendingToy, setPendingToy] = useState<string | null>(null);
    useEffect(() => {
        if (selectedMenu !== '내 동물') setPendingToy(null);
    }, [selectedMenu]);
    const [dashboardBanner, setDashboardBanner] = useState(bannerForTime);
    const [weather, setWeather] = useState<Weather | null>(null);
    useEffect(() => {
        let disposed = false;
        let running = false;
        let nextFetchAt = 0;
        const controller = new AbortController();

        async function refreshWeather() {
            if (document.hidden || running || Date.now() < nextFetchAt) return;
            running = true;
            nextFetchAt = Date.now() + 10 * 60000;
            try {
                const value = await apiRequest<Weather>('/client/weather', {
                    credentials: 'omit', signal: AbortSignal.any([controller.signal, AbortSignal.timeout(12000)]),
                });
                if (disposed) return;
                setWeather(value);
                const refreshAt = Date.parse(value.nextRefreshAt);
                if (Number.isFinite(refreshAt)) nextFetchAt = Math.max(Date.now() + 60000, refreshAt);
            } catch {
                if (!disposed) setWeather(null);
            } finally {
                running = false;
            }
        }

        void refreshWeather();
        const timer = window.setInterval(() => {
            void refreshWeather();
        }, 60000);
        const onVisible = () => {
            void refreshWeather();
        };
        window.addEventListener('focus', onVisible);
        document.addEventListener('visibilitychange', onVisible);
        return () => {
            disposed = true;
            controller.abort();
            window.clearInterval(timer);
            window.removeEventListener('focus', onVisible);
            document.removeEventListener('visibilitychange', onVisible);
        };
    }, []);
    useEffect(() => {
        const updateBanner = () => setDashboardBanner(bannerForTime());
        const timer = window.setInterval(updateBanner, 60000);
        window.addEventListener('focus', updateBanner);
        document.addEventListener('visibilitychange', updateBanner);
        return () => {
            window.clearInterval(timer);
            window.removeEventListener('focus', updateBanner);
            document.removeEventListener('visibilitychange', updateBanner);
        };
    }, []);
    const weatherIsFresh = weather?.observedAt && Date.now() - Date.parse(weather.observedAt) <= 3 * 60 * 60000;
    let banner = dashboardBanner;
    if (weatherIsFresh && weather.mode === 'rain') banner = rainBanner;
    if (weatherIsFresh && weather.mode === 'snow') banner = snowBanner;
    const menu = profile?.authenticated ? selectedMenu : '대시보드';

    function selectMenu(item: string) {
        if (item !== '대시보드' && !profile?.authenticated) {
            onRequireLogin();
            return;
        }
        setMenu(item);
    }

    async function openFarm() {
        if (!profile?.authenticated) {
            onRequireLogin();
            return;
        }
        if (!profile.farmName) {
            onRequireFarm();
            return;
        }
        if (window.desktop) await window.desktop.openFarm();
        else window.open('/?view=farm', '_blank', 'noopener,noreferrer');
    }

    return <div className="dashboard">
        <aside className="sidebar">
            <a className="brand" href="#"><img src={logo} alt="Tiny Days"/></a>
            <div className="sidebar-profile">
                <section className="sidebar-account" aria-label="내정보">
                    {profile?.authenticated ? <>
                        {profile.farmGradeName &&
                                <div className="account-grade" aria-label={`농장등급 ${profile.farmGradeName}`}>
                                    <FarmGradeIcon grade={profile.farmGrade}/>
                                    <span>{profile.farmGradeName} 등급</span>
                                </div>}
                        {profile.farmName && <div className="account-farm-info">
                            <p className="account-farm-label">농장명</p>
                            <p className="account-name">{profile.farmName} 농장</p>
                            <p className="account-points-label">포인트</p>
                            <p className="account-name">{BigInt(profile.points ?? '0').toLocaleString('ko-KR')} 포인트</p>
                        </div>}
                        <button className="primary account-login account-open" onClick={openFarm}>
                            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                                 strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                                <path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1Z"/>
                            </svg>
                            농장 열기
                        </button>
                    </> : <button className="google-login account-login" onClick={onLogin} disabled={loginDisabled}>
                        <GoogleIcon/><span>Google 로그인</span></button>}
                    {!profile?.authenticated && loginFeedback}
                </section>
                {profile?.authenticated && <div className="account-actions">
                    <button className="text-button account-info" onClick={() => selectMenu('내 정보')}>내 정보</button>
                    <button className="text-button account-logout" onClick={onLogout}>로그아웃</button>
                </div>}
            </div>
            <nav aria-label="주 메뉴">{menus.map(item => <button key={item}
                                                              className={menu === item ? 'nav-item active' : 'nav-item'}
                                                              onClick={() => selectMenu(item)}>{item}</button>)}</nav>
        </aside>
        <main className="main">
            {menu !== '내 정보' && <div className="menu-page-heading"><MenuTitle key={menu} title={menu}/></div>}
            {menu === '동물 보호소' && <div className="shelter-refresh"><ShelterRefreshCountdown/></div>}
            {menu === '대시보드' ? <>
                <section className="hero">
                    <div className="farm-art" aria-hidden="true"><img src={banner} alt=""/></div>
                </section>
                {weather?.observedAt && <p className="weather-source">서울 날씨 · 자료 출처 <a
                        href="https://www.data.go.kr/data/15084084/openapi.do" target="_blank"
                        rel="noopener noreferrer">기상청 단기예보 조회서비스 (공공데이터포털)</a></p>}
                <div className="cards"><DashboardBoard/>
                    <article className="dashboard-coming-soon"><p>준비중...</p></article>
                </div>
                <AnimalStatusSummary hasFarm={!!profile?.authenticated && !!profile.farmName}/>
            </> : menu === '내 정보' ? <AccountOverview onWithdrawn={onWithdrawn}/> : menu === '동물병원' ?
                    <OwnedAnimals hospital onShelter={() => selectMenu('동물 보호소')}/> : menu === '상점' ?
                            <CareShop/> : menu === '가방' ? <FarmTileInventory onEquipToy={id => {
                                setPendingToy(id);
                                selectMenu('내 동물');
                            }}/> : menu === '도감' ? <AnimalCollection/> : menu === '동물 보호소' ?
                                    <AnimalShelter hasFarm={!!profile?.farmName} onRequireFarm={onRequireFarm}
                                                   onAdopted={() => selectMenu('내 동물')}/> : menu === '내 동물' ?
                                            <OwnedAnimals pendingToy={pendingToy}
                                                          onFinishEquip={() => setPendingToy(null)} onShelter={() => {
                                                setPendingToy(null);
                                                selectMenu('동물 보호소');
                                            }}/> :
                                            <section className="empty-panel"><span className="pill">COMING SOON</span>
                                                <h2>{menu === '내 정보' ? '나의 계정' : `${menu} 화면을 준비하고 있어요.`}</h2><p>이 기능을
                                                    준비하고 있어요.<br/>게임 기능은 순차적으로 준비하고 있어요.</p>
                                                <button className="secondary" onClick={() => setMenu('대시보드')}>대시보드으로
                                                    돌아가기
                                                </button>
                                            </section>}
        </main>
        <WindowOpacity/>
    </div>;
}
