import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  createApartment,
  deleteApartment,
  getApartmentById,
  listAllActiveApartments,
  listApartments,
  listFloors,
  restoreApartment,
  updateApartment,
} from './apartmentApi.js';
import apiClient from './client.js';
import {
  changeHouseholdHead,
  createHousehold,
  endHousehold,
  getHouseholdById,
  listHouseholds,
  updateHousehold,
} from './householdApi.js';

describe('apartmentApi and householdApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('listFloors and listApartments preserve boolean includeDeleted and drop blank floorNumber', async () => {
    const getSpy = vi
      .spyOn(apiClient, 'get')
      .mockResolvedValueOnce({ data: { success: true, data: [{ id: 1, number: 1, type: 'KIOT' }] } })
      .mockResolvedValueOnce({
        data: { success: true, data: { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 } },
      })
      .mockResolvedValueOnce({
        data: { success: true, data: { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 } },
      });

    const floors = await listFloors();
    expect(floors).toEqual([{ id: 1, number: 1, type: 'KIOT' }]);
    expect(getSpy).toHaveBeenNthCalledWith(1, '/api/admin/floors');

    await listApartments({
      page: 0,
      size: 20,
      sort: 'code,asc',
      floorNumber: '',
      type: '   ',
      status: 'VACANT',
      keyword: '  T06  ',
      includeDeleted: false,
      extraIgnored: 'abc',
    });
    expect(getSpy).toHaveBeenNthCalledWith(2, '/api/admin/apartments', {
      params: { page: 0, size: 20, sort: 'code,asc', status: 'VACANT', keyword: 'T06', includeDeleted: false },
    });

    await listApartments({ floorNumber: '6', includeDeleted: true });
    expect(getSpy).toHaveBeenNthCalledWith(3, '/api/admin/apartments', {
      params: { floorNumber: 6, includeDeleted: true },
    });
  });

  it('listAllActiveApartments loops across multiple pages and concatenates items', async () => {
    const getSpy = vi
      .spyOn(apiClient, 'get')
      .mockResolvedValueOnce({
        data: {
          success: true,
          data: { items: [{ id: 1, code: 'T01-01' }], page: 0, size: 100, totalItems: 150, totalPages: 2 },
        },
      })
      .mockResolvedValueOnce({
        data: {
          success: true,
          data: { items: [{ id: 2, code: 'T30-02' }], page: 1, size: 100, totalItems: 150, totalPages: 2 },
        },
      });

    const items = await listAllActiveApartments();

    expect(items).toEqual([
      { id: 1, code: 'T01-01' },
      { id: 2, code: 'T30-02' },
    ]);
    expect(getSpy).toHaveBeenCalledTimes(2);
    expect(getSpy).toHaveBeenNthCalledWith(1, '/api/admin/apartments', {
      params: { page: 0, size: 100, includeDeleted: false, sort: 'code,asc' },
    });
    expect(getSpy).toHaveBeenNthCalledWith(2, '/api/admin/apartments', {
      params: { page: 1, size: 100, includeDeleted: false, sort: 'code,asc' },
    });
  });

  it('getApartmentById, createApartment, updateApartment, deleteApartment, and restoreApartment send strict payloads', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({ data: { success: true, data: { id: 5 } } });
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({ data: { success: true, data: { id: 10 } } });
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({ data: { success: true, data: { id: 10 } } });
    const delSpy = vi.spyOn(apiClient, 'delete').mockResolvedValue({ data: { success: true, data: null } });

    await getApartmentById(5);
    await createApartment({
      floorId: '6',
      code: '  T06-09  ',
      area: '75.50',
      type: 'STANDARD',
      status: 'VACANT',
      deleted: false,
      extraField: 'drop',
    });
    await updateApartment(10, {
      floorId: 99,
      code: 'IGNORED',
      area: '88.25',
      type: 'STANDARD',
      status: 'OCCUPIED',
    });
    await deleteApartment(10);
    await restoreApartment(10);

    expect(getSpy).toHaveBeenCalledWith('/api/admin/apartments/5');
    expect(postSpy).toHaveBeenCalledWith('/api/admin/apartments', {
      floorId: 6,
      code: 'T06-09',
      area: 75.5,
      type: 'STANDARD',
      status: 'VACANT',
    });
    expect(putSpy).toHaveBeenNthCalledWith(1, '/api/admin/apartments/10', {
      area: 88.25,
      type: 'STANDARD',
      status: 'OCCUPIED',
    });
    expect(delSpy).toHaveBeenCalledWith('/api/admin/apartments/10');
    expect(putSpy).toHaveBeenNthCalledWith(2, '/api/admin/apartments/10/restore');
  });

  it('listHouseholds and getHouseholdById drop blank apartmentId instead of sending 0', async () => {
    const getSpy = vi
      .spyOn(apiClient, 'get')
      .mockResolvedValueOnce({
        data: { success: true, data: { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 } },
      })
      .mockResolvedValueOnce({
        data: { success: true, data: { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 } },
      })
      .mockResolvedValueOnce({ data: { success: true, data: { id: 4, code: 'HO-T0601', members: [] } } });

    await listHouseholds({ page: 0, size: 20, apartmentId: '   ', status: 'ACTIVE', keyword: '  HO  ', bogus: 1 });
    await listHouseholds({ apartmentId: '12' });
    const detail = await getHouseholdById(4);

    expect(getSpy).toHaveBeenNthCalledWith(1, '/api/admin/households', {
      params: { page: 0, size: 20, status: 'ACTIVE', keyword: 'HO' },
    });
    expect(getSpy).toHaveBeenNthCalledWith(2, '/api/admin/households', {
      params: { apartmentId: 12 },
    });
    expect(getSpy).toHaveBeenNthCalledWith(3, '/api/admin/households/4');
    expect(detail).toEqual({ id: 4, code: 'HO-T0601', members: [] });
  });

  it('createHousehold, updateHousehold, changeHouseholdHead, and endHousehold normalize blanks to null and strip extra fields', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({ data: { success: true, data: { id: 21 } } });
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({ data: { success: true, data: { id: 21 } } });

    await createHousehold({
      apartmentId: '8',
      code: '  HO-T0801  ',
      startDate: '2026-12-01',
      status: 'ENDED',
      headResident: {
        fullName: '  Nguyễn Văn Chủ  ',
        dateOfBirth: '1988-05-12',
        gender: 'MALE',
        identityNumber: '   ',
        phone: '',
        relationshipToHead: '  ',
        residenceType: 'PERMANENT',
        role: 'ADMIN',
      },
    });
    await updateHousehold(21, { code: '  HO-T0801-M  ', startDate: '2026-12-02', status: 'ENDED' });
    await changeHouseholdHead(21, { headResidentId: '33', effectiveDate: '2026-12-10', reason: '   ', extra: 1 });
    await endHousehold(21, { endDate: '2026-12-31', reason: '  Chuyển nơi ở  ', status: 'ACTIVE' });

    expect(postSpy).toHaveBeenCalledWith('/api/admin/households', {
      apartmentId: 8,
      code: 'HO-T0801',
      startDate: '2026-12-01',
      headResident: {
        fullName: 'Nguyễn Văn Chủ',
        dateOfBirth: '1988-05-12',
        gender: 'MALE',
        identityNumber: null,
        phone: null,
        relationshipToHead: null,
        residenceType: 'PERMANENT',
      },
    });
    expect(putSpy).toHaveBeenNthCalledWith(1, '/api/admin/households/21', {
      code: 'HO-T0801-M',
      startDate: '2026-12-02',
    });
    expect(putSpy).toHaveBeenNthCalledWith(2, '/api/admin/households/21/head', {
      headResidentId: 33,
      effectiveDate: '2026-12-10',
      reason: null,
    });
    expect(putSpy).toHaveBeenNthCalledWith(3, '/api/admin/households/21/end', {
      endDate: '2026-12-31',
      reason: 'Chuyển nơi ở',
    });
  });
});
