import Toast from './Toast';
import {useState} from 'react';
import {auth} from '../api/auth';

export default function LegalLinks({showContact = true, sidebar = false}: {showContact?: boolean; sidebar?: boolean}) {
    const [error, setError] = useState('');
    const pages = sidebar
        ? [['privacy', '개인정보처리방침'], ['terms', '이용약관'], ['contact', '문의하기']]
        : [['terms', '이용약관'], ['privacy', '개인정보처리방침'], ['contact', '문의하기']];
    return <div className="legal-links">
        <nav aria-label="이용 안내">{pages.filter(([page]) => showContact || page !== 'contact').map(([page, label]) =>
            <button type="button" key={page} onClick={() => { setError(''); void auth('open-policy', {page}).catch(e => setError(e.message)); }}>{label}</button>)}</nav>
        <Toast message={error}/>
    </div>;
}
