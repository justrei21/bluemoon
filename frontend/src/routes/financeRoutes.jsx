import {
  AccountBookOutlined,
  BarChartOutlined,
  DashboardOutlined,
  DollarOutlined,
  FileTextOutlined,
  HeartOutlined,
  SwapOutlined,
  ThunderboltOutlined,
  WalletOutlined,
} from '@ant-design/icons';
import FeeRatesPage from '../features/fee/pages/FeeRatesPage.jsx';
import BillingPage from '../features/billing/pages/BillingPage.jsx';
import UtilityBatchPage from '../features/billing/pages/UtilityBatchPage.jsx';
import InvoiceDetailPage from '../features/billing/pages/InvoiceDetailPage.jsx';
import InvoiceListPage from '../features/billing/pages/InvoiceListPage.jsx';
import PaymentPage from '../features/payment/pages/PaymentPage.jsx';
import ContributionPage from '../features/contribution/pages/ContributionPage.jsx';
import StatisticsPage from '../features/statistics/pages/StatisticsPage.jsx';
import DashboardPage from '../features/statistics/pages/DashboardPage.jsx';
import ReconciliationPage from '../features/reconciliation/pages/ReconciliationPage.jsx';

export const financeMenuItems = [
  {
    key: '/admin/dashboard',
    icon: <DashboardOutlined />,
    label: 'Tổng quan',
  },
  {
    key: '/admin/fee-units',
    icon: <DollarOutlined />,
    label: 'Đơn giá',
  },
  {
    key: '/admin/billing',
    icon: <FileTextOutlined />,
    label: 'Đợt thu & Khoản thu',
  },
  {
    key: '/admin/utility-bills',
    icon: <ThunderboltOutlined />,
    label: 'Tiện ích theo lô',
  },
  {
    key: '/admin/invoices',
    icon: <AccountBookOutlined />,
    label: 'Hóa đơn',
  },
  {
    key: '/admin/payments',
    icon: <WalletOutlined />,
    label: 'Thu phí trực tiếp',
  },
  {
    key: '/admin/contributions',
    icon: <HeartOutlined />,
    label: 'Quỹ & Đóng góp',
  },
  {
    key: '/admin/reconciliation',
    icon: <SwapOutlined />,
    label: 'Đối soát giao dịch',
  },
  {
    key: '/admin/statistics',
    icon: <BarChartOutlined />,
    label: 'Thống kê',
  },
];

export const financeAdminRoutes = [
  {
    path: 'dashboard',
    element: <DashboardPage />,
  },
  {
    path: 'fee-units',
    element: <FeeRatesPage />,
  },
  {
    path: 'billing',
    element: <BillingPage />,
  },
  {
    path: 'utility-bills',
    element: <UtilityBatchPage />,
  },
  {
    path: 'invoices',
    element: <InvoiceListPage />,
  },
  {
    path: 'invoices/:id',
    element: <InvoiceDetailPage />,
  },
  {
    path: 'payments',
    element: <PaymentPage />,
  },
  {
    path: 'contributions',
    element: <ContributionPage />,
  },
  {
    path: 'statistics',
    element: <StatisticsPage />,
  },
  {
    path: 'reconciliation',
    element: <ReconciliationPage />,
  },
];
