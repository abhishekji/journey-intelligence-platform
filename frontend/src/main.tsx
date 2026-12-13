import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import App from './App';
import { DateRangeProvider } from './hooks/useDateRange';
import { LiveProvider } from './hooks/useLive';
import './style.css';

window.addEventListener('unhandledrejection', (e) => console.error('Unhandled promise rejection', e.reason));

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <BrowserRouter>
      <DateRangeProvider>
        <LiveProvider>
          <App />
        </LiveProvider>
      </DateRangeProvider>
    </BrowserRouter>
  </React.StrictMode>,
);
