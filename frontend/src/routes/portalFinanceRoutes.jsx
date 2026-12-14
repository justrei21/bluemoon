import MyBillsPage from '../features/portal/finance/MyBillsPage.jsx';
import MyHistoryPage from '../features/portal/finance/MyHistoryPage.jsx';

/**
 * Route Portal Tài chính (Phase 2 — Nhóm 2, feat/P2-group2-finance-sepay-report).
 */
export const portalFinanceRoutes = [
  {
    path: '/portal/bills',
    element: <MyBillsPage />,
  },
  {
    path: '/portal/history',
    element: <MyHistoryPage />,
  },
];
