import { afterEach, describe, expect, it, vi } from 'vitest';
import { listAuditLogs } from './auditApi.js';
import apiClient from './client.js';
import {
  approveUser,
  createAdmin,
  getUserById,
  linkResident,
  listUsers,
  lockUser,
  rejectUser,
  unlockUser,
} from './userApi.js';

describe('userApi and auditApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('listUsers sends GET /api/admin/users with cleaned non-empty query params only', async () => {
    const pagePayload = { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 };
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { success: true, data: pagePayload },
    });

    const result = await listUsers({
      page: 0,
      size: 20,
      sort: 'createdAt,desc',
      status: 'PENDING',
      role: '',
      keyword: '   ',
      ignoredExtra: 'nope',
    });

    expect(getSpy).toHaveBeenCalledWith('/api/admin/users', {
      params: { page: 0, size: 20, sort: 'createdAt,desc', status: 'PENDING' },
    });
    expect(result).toEqual(pagePayload);
  });

  it('getUserById sends GET /api/admin/users/:id and unwraps data', async () => {
    const detail = { id: 7, username: 'cu_dan_07', tokenVersion: 2 };
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { success: true, data: detail },
    });

    const result = await getUserById(7);

    expect(getSpy).toHaveBeenCalledWith('/api/admin/users/7');
    expect(result).toEqual(detail);
  });

  it('createAdmin sends POST /api/admin/users/admins with 5 whitelisted fields and preserves password spaces', async () => {
    const created = { id: 3, username: 'admin_moi', role: 'ADMIN', status: 'ACTIVE' };
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { success: true, data: created },
    });

    const result = await createAdmin({
      username: '  admin_moi  ',
      password: '  StrongPass 123!  ',
      confirmPassword: '  StrongPass 123!  ',
      fullName: '  Quản Trị Mới  ',
      email: '  admin_moi@bluemoon.local  ',
      phone: '  0912345678  ',
      role: 'USER',
      status: 'PENDING',
    });

    expect(postSpy).toHaveBeenCalledWith('/api/admin/users/admins', {
      username: 'admin_moi',
      password: '  StrongPass 123!  ',
      fullName: 'Quản Trị Mới',
      email: 'admin_moi@bluemoon.local',
      phone: '0912345678',
    });
    expect(result).toEqual(created);
  });

  it('approveUser sends empty object when residentId is blank/null/undefined and numeric residentId otherwise', async () => {
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({
      data: { success: true, data: { id: 10, status: 'ACTIVE' } },
    });

    await approveUser(10, '');
    await approveUser(10, '   ');
    await approveUser(10, null);
    await approveUser(10, undefined);
    await approveUser(10, '12');

    expect(putSpy.mock.calls[0]).toEqual(['/api/admin/users/10/approve', {}]);
    expect(putSpy.mock.calls[1]).toEqual(['/api/admin/users/10/approve', {}]);
    expect(putSpy.mock.calls[2]).toEqual(['/api/admin/users/10/approve', {}]);
    expect(putSpy.mock.calls[3]).toEqual(['/api/admin/users/10/approve', {}]);
    expect(putSpy.mock.calls[4]).toEqual(['/api/admin/users/10/approve', { residentId: 12 }]);
  });

  it('rejectUser and lockUser send trimmed reason or empty object when omitted', async () => {
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({
      data: { success: true, data: { id: 11 } },
    });

    await rejectUser(11, '   ');
    await rejectUser(11, '  Sai hồ sơ  ');
    await lockUser(12, null);
    await lockUser(12, '  Vi phạm nội quy  ');

    expect(putSpy.mock.calls[0]).toEqual(['/api/admin/users/11/reject', {}]);
    expect(putSpy.mock.calls[1]).toEqual([
      '/api/admin/users/11/reject',
      { reason: 'Sai hồ sơ' },
    ]);
    expect(putSpy.mock.calls[2]).toEqual(['/api/admin/users/12/lock', {}]);
    expect(putSpy.mock.calls[3]).toEqual([
      '/api/admin/users/12/lock',
      { reason: 'Vi phạm nội quy' },
    ]);
  });

  it('linkResident coerces residentId to number and unlockUser sends PUT without body', async () => {
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({
      data: { success: true, data: { id: 15, status: 'ACTIVE' } },
    });

    await linkResident(15, '24');
    await unlockUser(15);

    expect(putSpy.mock.calls[0]).toEqual([
      '/api/admin/users/15/link-resident',
      { residentId: 24 },
    ]);
    expect(putSpy.mock.calls[1]).toEqual(['/api/admin/users/15/unlock']);
  });

  it('listAuditLogs sends GET /api/admin/audit-logs with cleaned params and numeric IDs', async () => {
    const pagePayload = { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 };
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { success: true, data: pagePayload },
    });

    const result = await listAuditLogs({
      page: 0,
      size: 20,
      actorUserId: '',
      action: '  USER_APPROVE  ',
      entityType: null,
      entityId: '18',
      fromDate: '2026-12-01',
      toDate: '2026-12-08',
    });

    expect(getSpy).toHaveBeenCalledWith('/api/admin/audit-logs', {
      params: {
        page: 0,
        size: 20,
        action: 'USER_APPROVE',
        entityId: 18,
        fromDate: '2026-12-01',
        toDate: '2026-12-08',
      },
    });
    expect(result).toEqual(pagePayload);
  });
});
