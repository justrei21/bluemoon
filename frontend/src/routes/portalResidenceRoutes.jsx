import UserNotificationsPage from '../features/notification/pages/UserNotificationsPage.jsx';
import MyApartmentPage from '../features/portal/residence/MyApartmentPage.jsx';

export const portalResidenceRoutes = [
  {
    path: '/portal/apartment',
    element: <MyApartmentPage />,
  },
  {
    path: '/portal/notifications',
    element: <UserNotificationsPage />,
  },
];
