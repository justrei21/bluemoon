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
    element: (
      <PlaceholderPage
        title="Tổng quan quản trị"
        taskCode="A3-03"
        description="Báo cáo nhanh tình trạng căn hộ, thu phí và đóng góp."
      />
    ),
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
    element: (
      <PlaceholderPage
        title="Khoản thu & Hóa đơn"
        taskCode="A2-01"
        description="Gom Bill chưa trả cùng hộ thành Invoice và quản lý hủy hóa đơn."
      />
    ),
  },
  {
    path: 'payments',
    element: (
      <PlaceholderPage
        title="Thu phí trực tiếp"
        taskCode="A2-02"
        description="Ghi nhận thanh toán trực tiếp cho hóa đơn hoặc Bill lẻ."
      />
    ),
  },
  {
    path: 'contributions',
    element: (
      <PlaceholderPage
        title="Quỹ & Đợt đóng góp tự nguyện"
        taskCode="A3-01 / A3-02"
        description="Quản lý loại quỹ, đợt thu và ghi nhận hộ đóng góp."
      />
    ),
  },
  {
    path: 'statistics',
    element: (
      <PlaceholderPage
        title="Thống kê thu phí & đóng góp"
        taskCode="A3-03"
        description="Thống kê phải thu, đã thu, còn nợ và quỹ tự nguyện."
      />
    ),
  },
];
