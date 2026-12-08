import { ConfigProvider } from 'antd';
import viVN from 'antd/locale/vi_VN';
import { useEffect } from 'react';
import { BrowserRouter, useNavigate } from 'react-router-dom';
import { setUnauthorizedHandler } from './api/client.js';
import AppRoutes from './routes/index.jsx';

function AppShell() {
  const navigate = useNavigate();

  useEffect(() => {
    setUnauthorizedHandler(() => {
      navigate('/login', { replace: true });
    });
    return () => {
      setUnauthorizedHandler(null);
    };
  }, [navigate]);

  return <AppRoutes />;
}

export default function App() {
  return (
    <ConfigProvider locale={viVN}>
      <BrowserRouter>
        <AppShell />
      </BrowserRouter>
    </ConfigProvider>
  );
}
