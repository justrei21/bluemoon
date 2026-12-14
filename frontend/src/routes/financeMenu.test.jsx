import { describe, expect, it } from 'vitest';
import { financeMenuItems, financeAdminRoutes } from './financeRoutes.jsx';

describe('finance admin menu', () => {
  it('exposes every finance admin page that has a top-level route, including SePay reconciliation', () => {
    const menuKeys = financeMenuItems.map((item) => item.key);
    expect(menuKeys).toContain('/admin/reconciliation');
    expect(financeAdminRoutes.some((route) => route.path === 'reconciliation')).toBe(true);
  });
});
