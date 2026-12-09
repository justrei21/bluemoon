/**
 * financeRoutes.jsx — Routes phần Tài chính (Nhóm A sở hữu).
 * Import vào routes/index.jsx, không conflict với residenceRoutes.jsx của Nhóm B.
 */
import InvoiceDetailPage from '../features/billing/pages/InvoiceDetailPage';
import InvoiceListPage from '../features/billing/pages/InvoiceListPage';
import PaymentPage from '../features/payment/pages/PaymentPage';

/** Dùng như children của AdminLayout route */
export const financeRoutes = [
  {
    path: 'billing/invoices',
    element: <InvoiceListPage />,
  },
  {
    path: 'billing/invoices/:id',
    element: <InvoiceDetailPage />,
  },
  {
    path: 'payment',
    element: <PaymentPage />,
  },
];
