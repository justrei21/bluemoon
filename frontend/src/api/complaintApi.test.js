import { afterEach, describe, expect, it, vi } from 'vitest';
import apiClient from './client.js';
import {
  createMyComplaint,
  getMyComplaint,
  listAdminComplaints,
  listMyComplaints,
  updateAdminComplaint,
} from './complaintApi.js';

describe('complaintApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('calls portal endpoints and only sends whitelisted fields when creating', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({ data: { success: true, data: { id: 1 } } });
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({ data: { success: true, data: { id: 2 } } });

    await listMyComplaints({ page: 1, size: 10, status: 'OPEN' });
    await getMyComplaint(7);
    await createMyComplaint({ title: '  Mất nước ', content: ' Từ sáng ', category: 'FACILITY', householdId: 9 });

    expect(getSpy).toHaveBeenNthCalledWith(1, '/api/portal/complaints', { params: { page: 1, size: 10, status: 'OPEN' } });
    expect(getSpy).toHaveBeenNthCalledWith(2, '/api/portal/complaints/7');
    expect(postSpy).toHaveBeenCalledWith('/api/portal/complaints', {
      title: 'Mất nước',
      content: 'Từ sáng',
      category: 'FACILITY',
    });
  });

  it('calls admin endpoints with trimmed keyword and PATCH body', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({ data: { success: true, data: { items: [] } } });
    const patchSpy = vi.spyOn(apiClient, 'patch').mockResolvedValue({ data: { success: true, data: { id: 5 } } });

    await listAdminComplaints({ page: 0, size: 20, status: 'OPEN', keyword: '  ồn ' });
    await updateAdminComplaint(5, { status: 'IN_PROGRESS', adminResponse: '   ' });
    await updateAdminComplaint(5, { status: 'RESOLVED', adminResponse: ' Đã sửa ' });

    expect(getSpy).toHaveBeenCalledWith('/api/admin/complaints', {
      params: { page: 0, size: 20, status: 'OPEN', keyword: 'ồn' },
    });
    expect(patchSpy).toHaveBeenNthCalledWith(1, '/api/admin/complaints/5', { status: 'IN_PROGRESS' });
    expect(patchSpy).toHaveBeenNthCalledWith(2, '/api/admin/complaints/5', { status: 'RESOLVED', adminResponse: 'Đã sửa' });
  });

  it('rejects invalid IDs before calling the server', async () => {
    const getSpy = vi.spyOn(apiClient, 'get');
    await expect(getMyComplaint(0)).rejects.toThrow();
    expect(getSpy).not.toHaveBeenCalled();
  });
});
