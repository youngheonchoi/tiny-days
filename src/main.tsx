import React, { Suspense, lazy } from 'react';
import { createRoot } from 'react-dom/client';
import './style.css';

const Dashboard = lazy(() => import('./ui/App'));
const Farm = lazy(() => import('./game/Farm'));
const isFarm = new URLSearchParams(location.search).get('view') === 'farm';
document.documentElement.dataset.view = isFarm ? 'farm' : 'dashboard';
createRoot(document.getElementById('root')!).render(
  <React.StrictMode><Suspense fallback={null}>{isFarm ? <Farm /> : <Dashboard />}</Suspense></React.StrictMode>,
);
