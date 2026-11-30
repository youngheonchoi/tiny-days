import { useState } from 'react';
import type { Profile } from '../api/auth';

const menus = ['내 농장', '동물 리스트', '인벤토리', '거래소', '친구', '마이페이지'] as const;
export default function Dashboard({ profile, onLogout }: { profile: Profile; onLogout: () => void }) {
  const [menu, setMenu] = useState<string>('내 농장');
  const [notice, setNotice] = useState('');
  async function openFarm() {
    if (window.desktop) await window.desktop.openFarm();
    else window.open('/?view=farm', '_blank', 'noopener,noreferrer');
    setNotice('미리보기 농장을 열었어요. 현재 동물과 수치는 저장되지 않습니다.');
  }
  return <div className="dashboard">
    <aside className="sidebar">
      <a className="brand" href="#">tiny days<span>작은 일상, 나의 농장</span></a>
      <div className="preview-badge">개발 미리보기</div>
      <nav aria-label="주 메뉴">{menus.map((item, index) => <button key={item} className={menu === item ? 'nav-item active' : 'nav-item'} onClick={() => setMenu(item)}><span className="nav-number">0{index + 1}</span>{item}</button>)}</nav>
      <div className="sidebar-bottom">PHASER + ELECTRON<br /><span>나만의 바탕화면 농장</span></div>
    </aside>
    <main className="main">
<header><span>{profile.farmName}</span><div className="dashboard-account"><span>{profile.nickname}</span><button className="secondary" onClick={onLogout}>로그아웃</button></div></header>
      <section className="heading"><p className="eyebrow">WELCOME TO TINY DAYS</p><h1>{menu === '내 농장' ? profile.farmName : menu}</h1><p>작업하는 동안에도 곁에 머무는 작은 농장.</p></section>
      {menu === '내 농장' ? <>
        <section className="hero"><div><span className="pill">DESKTOP FARM</span><h2>바탕화면 아래,<br />나만의 작은 세상</h2><p>농장을 열고 쿼카에게 먹이를 줘보세요.<br />동물과 빈 공간의 클릭 동작을 확인할 수 있어요.</p><button className="primary" onClick={openFarm}>미리보기 농장 열기 <span>↗</span></button><button className="text-button" onClick={() => window.desktop?.hideFarm()}>농장 숨기기</button></div><div className="farm-art" aria-hidden="true"><div className="sun" /><div className="hill hill-back" /><div className="hill" /><div className="house">⌂</div><div className="quokka-preview"><span /></div><div className="art-caption">A LITTLE PLACE TO GROW</div></div></section>
        <div className="cards"><article><span className="card-label">01 / COMPANIONS</span><h3>작은 만남의 시작</h3><p>동물을 돌보고 세 단계의 성장을 함께해요.</p><button className="text-button" onClick={() => setMenu('동물 리스트')}>동물 리스트 보기 →</button></article><article><span className="card-label">02 / DAILY VISITORS</span><h3>오늘은 누가 올까요?</h3><p>지역과 날씨에 따라 달라지는 방문 동물.<br />방문 시간은 09:00–23:59 예정이에요.</p></article></div>
      </> : <section className="empty-panel"><span className="pill">COMING SOON</span><h2>{menu === '마이페이지' ? '나의 계정' : `${menu} 화면을 준비하고 있어요.`}</h2><p>이 기능을 준비하고 있어요.<br />게임 기능은 순차적으로 준비하고 있어요.</p><button className="secondary" onClick={() => setMenu('내 농장')}>내 농장으로 돌아가기</button></section>}
      <p className="notice" role="status">{notice || '농장 이름은 저장되었어요. 현재 미리보기의 동물과 수치는 저장되지 않습니다.'}</p>
    </main>
  </div>;
}
