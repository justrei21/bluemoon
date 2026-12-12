import { afterEach, describe, expect, it, vi } from 'vitest';
import apiClient from './client.js';
import {
  cancelVehicle,
  getVehicleById,
  listAllHouseholds,
  listVehicles,
  registerVehicle,
} from './vehicleApi.js';

describe('vehicleApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('listVehicles preserves page=0, parses positive householdId, trims strings, and drops blank or invalid values', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: {
        data: { items: [{ id: 1, plate: '29B1-12345' }], page: 0, size: 20, totalItems: 1, totalPages: 1 },
      },
    });

    const result = await listVehicles({
      page: 0,
      size: '20',
      sort: ' createdAt,desc ',
      householdId: '12',
      apartmentCode: ' T06-01 ',
      type: 'MOTORBIKE',
      status: 'ACTIVE',
      plate: ' 29b1 ',
      ignoredExtra: 'nope',
    });

    expect(getSpy).toHaveBeenCalledWith('/api/admin/vehicles', {
      params: {
        page: 0,
        size: 20,
        sort: 'createdAt,desc',
        householdId: 12,
        apartmentCode: 'T06-01',
        type: 'MOTORBIKE',
        status: 'ACTIVE',
        plate: '29b1',
      },
    });
    expect(result.items).toHaveLength(1);

    await listVehicles({
      page: 0,
      householdId: '',
      apartmentCode: '   ',
      plate: '',
      type: null,
      status: undefined,
    });
    expect(getSpy).toHaveBeenLastCalledWith('/api/admin/vehicles', { params: { page: 0 } });

    await listVehicles({ householdId: '   ', page: 0 });
    expect(getSpy).toHaveBeenLastCalledWith('/api/admin/vehicles', { params: { page: 0 } });

    await listVehicles({ householdId: '1.5', page: 0 });
    expect(getSpy).toHaveBeenLastCalledWith('/api/admin/vehicles', { params: { page: 0 } });
  });

  it('getVehicleById calls GET /api/admin/vehicles/{id} and unwraps data', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { data: { id: 5, plate: '30A-99999', type: 'CAR', status: 'ACTIVE' } },
    });

    const detail = await getVehicleById(5);
    expect(getSpy).toHaveBeenCalledWith('/api/admin/vehicles/5');
    expect(detail.plate).toBe('30A-99999');
  });

  it('registerVehicle sends strict 4-field whitelist and trims raw plate without altering case', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { data: { id: 10, plate: '29B1-12345', status: 'ACTIVE' } },
    });

    const created = await registerVehicle({
      householdId: '7',
      plate: '  29b1 - 12345  ',
      type: 'MOTORBIKE',
      registeredFrom: ' 2026-12-10 ',
      status: 'CANCELLED',
      extraField: 'strip-me',
    });

    expect(postSpy).toHaveBeenCalledWith('/api/admin/vehicles', {
      householdId: 7,
      plate: '29b1 - 12345',
      type: 'MOTORBIKE',
      registeredFrom: '2026-12-10',
    });
    expect(created.id).toBe(10);
  });

  it('cancelVehicle sends strict 1-field payload { registeredTo } to PUT /api/admin/vehicles/{id}/cancel', async () => {
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({
      data: { data: { id: 5, status: 'CANCELLED', registeredTo: '2026-12-20' } },
    });

    const cancelled = await cancelVehicle(5, {
      registeredTo: ' 2026-12-20 ',
      reason: 'not-in-contract',
    });

    expect(putSpy).toHaveBeenCalledWith('/api/admin/vehicles/5/cancel', {
      registeredTo: '2026-12-20',
    });
    expect(cancelled.status).toBe('CANCELLED');
  });

  it('listAllHouseholds paginates until totalPages and stops early on single page or empty page', async () => {
    const getSpy = vi
      .spyOn(apiClient, 'get')
      .mockResolvedValueOnce({
        data: { data: { items: [{ id: 1, code: 'HO-01' }], totalPages: 2 } },
      })
      .mockResolvedValueOnce({
        data: { data: { items: [{ id: 2, code: 'HO-02' }], totalPages: 2 } },
      });

    const multi = await listAllHouseholds();
    expect(multi).toHaveLength(2);
    expect(getSpy).toHaveBeenCalledTimes(2);
    expect(getSpy).toHaveBeenNthCalledWith(1, '/api/admin/households', {
      params: { page: 0, size: 100, sort: 'code,asc' },
    });
    expect(getSpy).toHaveBeenNthCalledWith(2, '/api/admin/households', {
      params: { page: 1, size: 100, sort: 'code,asc' },
    });

    getSpy.mockReset();
    getSpy.mockResolvedValueOnce({
      data: { data: { items: [{ id: 3, code: 'HO-03' }], totalPages: 1 } },
    });
    const single = await listAllHouseholds();
    expect(single).toHaveLength(1);
    expect(getSpy).toHaveBeenCalledTimes(1);

    getSpy.mockReset();
    getSpy.mockResolvedValueOnce({
      data: { data: { items: [], totalPages: 5 } },
    });
    const empty = await listAllHouseholds();
    expect(empty).toHaveLength(0);
    expect(getSpy).toHaveBeenCalledTimes(1);
  });
});
