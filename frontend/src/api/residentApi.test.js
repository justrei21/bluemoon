import { afterEach, describe, expect, it, vi } from 'vitest';
import apiClient from './client.js';
import {
  createResident,
  deleteResident,
  getResidentById,
  listAllApartments,
  listAllHouseholds,
  listAllResidents,
  listResidencyChanges,
  listResidents,
  recordResidencyChange,
  updateResident,
} from './residentApi.js';

describe('residentApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('listResidents preserves page=0, parses positive householdId, trims strings, and rejects blank/decimal IDs', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: {
        data: { items: [{ id: 1, fullName: 'Nguyễn Văn A' }], page: 0, size: 20, totalItems: 1, totalPages: 1 },
      },
    });

    const result = await listResidents({
      page: 0,
      size: '20',
      sort: ' createdAt,desc ',
      keyword: ' Nguyễn ',
      identityNumber: ' 001090 ',
      householdId: '12',
      apartmentCode: ' T06-01 ',
      residenceType: 'PERMANENT',
      status: 'ACTIVE',
      unknownKey: 'drop-me',
    });

    expect(getSpy).toHaveBeenCalledWith('/api/admin/residents', {
      params: {
        page: 0,
        size: 20,
        sort: 'createdAt,desc',
        keyword: 'Nguyễn',
        identityNumber: '001090',
        householdId: 12,
        apartmentCode: 'T06-01',
        residenceType: 'PERMANENT',
        status: 'ACTIVE',
      },
    });
    expect(result.items).toHaveLength(1);

    await listResidents({ page: 0, householdId: '', keyword: '   ', status: null });
    expect(getSpy).toHaveBeenLastCalledWith('/api/admin/residents', { params: { page: 0 } });

    await listResidents({ page: 0, householdId: '   ' });
    expect(getSpy).toHaveBeenLastCalledWith('/api/admin/residents', { params: { page: 0 } });

    await listResidents({ page: 0, householdId: '2.5' });
    expect(getSpy).toHaveBeenLastCalledWith('/api/admin/residents', { params: { page: 0 } });
  });

  it('getResidentById and deleteResident call matching endpoints and unwrap data', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { data: { id: 8, fullName: 'Trần Thị B' } },
    });
    const delSpy = vi.spyOn(apiClient, 'delete').mockResolvedValue({
      data: { data: null },
    });

    const detail = await getResidentById(8);
    expect(getSpy).toHaveBeenCalledWith('/api/admin/residents/8');
    expect(detail.fullName).toBe('Trần Thị B');

    const deleted = await deleteResident(8);
    expect(delSpy).toHaveBeenCalledWith('/api/admin/residents/8');
    expect(deleted).toBeNull();
  });

  it('createResident and updateResident send strict whitelisted payloads and normalize blank optional strings to null', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { data: { id: 21, fullName: 'Lê Minh C' } },
    });
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({
      data: { data: { id: 21, fullName: 'Lê Minh C2' } },
    });

    await createResident({
      householdId: '5',
      fullName: '  Lê Minh C  ',
      dateOfBirth: ' 2000-05-10 ',
      gender: 'MALE',
      identityNumber: '   ',
      phone: '',
      relationshipToHead: ' Con ',
      residenceType: 'PERMANENT',
      effectiveDate: ' 2026-12-01 ',
      reason: '  Chuyển đến  ',
      status: 'DECEASED',
      extra: 'strip',
    });

    expect(postSpy).toHaveBeenCalledWith('/api/admin/residents', {
      householdId: 5,
      fullName: 'Lê Minh C',
      dateOfBirth: '2000-05-10',
      gender: 'MALE',
      identityNumber: null,
      phone: null,
      relationshipToHead: 'Con',
      residenceType: 'PERMANENT',
      effectiveDate: '2026-12-01',
      reason: 'Chuyển đến',
    });

    await updateResident(21, {
      fullName: '  Lê Minh C2 ',
      dateOfBirth: ' 2000-05-11 ',
      gender: 'FEMALE',
      identityNumber: ' 001200001234 ',
      phone: '   ',
      relationshipToHead: ' Thành viên ',
      residenceType: 'TEMPORARY',
      householdId: 99,
      status: 'MOVED_OUT',
    });

    expect(putSpy).toHaveBeenCalledWith('/api/admin/residents/21', {
      fullName: 'Lê Minh C2',
      dateOfBirth: '2000-05-11',
      gender: 'FEMALE',
      identityNumber: '001200001234',
      phone: null,
      relationshipToHead: 'Thành viên',
      residenceType: 'TEMPORARY',
    });
  });

  it('listResidencyChanges cleans IDs/dates and recordResidencyChange forces toHouseholdId=null for non-MOVE_IN/TRANSFER types', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { data: { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 } },
    });
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { data: { id: 40, type: 'TRANSFER' } },
    });

    await listResidencyChanges({
      page: 0,
      size: 20,
      sort: ' effectiveDate,desc ',
      residentId: '9',
      householdId: '',
      apartmentId: '3.2',
      type: 'TRANSFER',
      fromDate: ' 2026-01-01 ',
      toDate: ' 2026-12-31 ',
      badParam: 'ignore',
    });

    expect(getSpy).toHaveBeenCalledWith('/api/admin/residency-changes', {
      params: {
        page: 0,
        size: 20,
        sort: 'effectiveDate,desc',
        residentId: 9,
        type: 'TRANSFER',
        fromDate: '2026-01-01',
        toDate: '2026-12-31',
      },
    });

    await recordResidencyChange({
      residentId: '9',
      type: 'TRANSFER',
      toHouseholdId: '14',
      relationshipToHead: ' Con ',
      effectiveDate: ' 2026-12-10 ',
      reason: '  Chuyển hộ  ',
      extraField: 'drop',
    });
    expect(postSpy).toHaveBeenNthCalledWith(1, '/api/admin/residency-changes', {
      residentId: 9,
      type: 'TRANSFER',
      toHouseholdId: 14,
      relationshipToHead: 'Con',
      effectiveDate: '2026-12-10',
      reason: 'Chuyển hộ',
    });

    await recordResidencyChange({
      residentId: '9',
      type: 'MOVE_OUT',
      toHouseholdId: '14',
      relationshipToHead: '   ',
      effectiveDate: ' 2026-12-12 ',
      reason: '',
    });
    expect(postSpy).toHaveBeenNthCalledWith(2, '/api/admin/residency-changes', {
      residentId: 9,
      type: 'MOVE_OUT',
      toHouseholdId: null,
      relationshipToHead: null,
      effectiveDate: '2026-12-12',
      reason: null,
    });
  });

  it('listAllHouseholds, listAllApartments, and listAllResidents paginate cleanly and support items/content fallback', async () => {
    const getSpy = vi
      .spyOn(apiClient, 'get')
      .mockResolvedValueOnce({ data: { data: { items: [{ id: 1, code: 'HO-01' }], totalPages: 2 } } })
      .mockResolvedValueOnce({ data: { data: { items: [{ id: 2, code: 'HO-02' }], totalPages: 2 } } });

    const households = await listAllHouseholds();
    expect(households).toHaveLength(2);
    expect(getSpy).toHaveBeenNthCalledWith(1, '/api/admin/households', {
      params: { page: 0, size: 100, sort: 'code,asc' },
    });
    expect(getSpy).toHaveBeenNthCalledWith(2, '/api/admin/households', {
      params: { page: 1, size: 100, sort: 'code,asc' },
    });

    getSpy.mockReset();
    getSpy.mockResolvedValueOnce({ data: { data: { content: [{ id: 3, code: 'T01-01' }], totalPages: 1 } } });
    const apartments = await listAllApartments();
    expect(apartments).toHaveLength(1);
    expect(getSpy).toHaveBeenCalledTimes(1);
    expect(getSpy).toHaveBeenCalledWith('/api/admin/apartments', {
      params: { page: 0, size: 100, includeDeleted: false, sort: 'code,asc' },
    });

    getSpy.mockReset();
    getSpy.mockResolvedValueOnce({ data: { data: { items: [], totalPages: 4 } } });
    const residents = await listAllResidents();
    expect(residents).toHaveLength(0);
    expect(getSpy).toHaveBeenCalledTimes(1);
    expect(getSpy).toHaveBeenCalledWith('/api/admin/residents', {
      params: { page: 0, size: 100, sort: 'fullName,asc' },
    });
  });
});
