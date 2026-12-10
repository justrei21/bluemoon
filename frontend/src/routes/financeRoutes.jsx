import {
  AccountBookOutlined,
  BarChartOutlined,
  DashboardOutlined,
  DollarOutlined,
  FileTextOutlined,
  HeartOutlined,
  ThunderboltOutlined,
  WalletOutlined,
} from '@ant-design/icons';
import PlaceholderPage from '../components/PlaceholderPage.jsx';
import InvoiceDetailPage from '../features/billing/pages/InvoiceDetailPage.jsx';
import InvoiceListPage from '../features/billing/pages/InvoiceListPage.jsx';
import PaymentPage from '../features/payment/pages/PaymentPage.jsx';
import ContributionPage from '../features/contribution/pages/ContributionPage.jsx';
import StatisticsPage from '../features/statistics/pages/StatisticsPage.jsx';
import DashboardPage from '../features/statistics/pages/DashboardPage.jsx';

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
    element: (
      <PlaceholderPage
        title="Quản lý Đơn giá"
        taskCode="A1-01"
        description="Danh mục 7 loại phí và lịch sử đơn giá theo loại căn."
      />
    ),
  },
  {
    path: 'billing',
    element: (
      <PlaceholderPage
        title="Đợt thu tháng & Khoản thu"
        taskCode="A1-02"
        description="Sinh phí định kỳ ngày 1 hàng tháng và tra cứu Bill."
      />
    ),
  },
  {
    path: 'utility-bills',
    element: (
      <PlaceholderPage
        title="Nhập tiện ích theo lô"
        taskCode="A1-03"
        description="Nhập điện, nước, internet theo lô kèm xem trước lỗi."
      />
    ),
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
];
