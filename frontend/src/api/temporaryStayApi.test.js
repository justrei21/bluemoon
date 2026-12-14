import { afterEach, describe, expect, it, vi } from 'vitest';
import apiClient from './client.js';
import {
  cancelTemporaryAbsence,
  cancelTemporaryResidence,
  convertTemporaryResidenceToPermanent,
  createTemporaryAbsence,
  createTemporaryResidence,
  endTemporaryAbsence,
  endTemporaryResidence,
  listTemporaryAbsences,
  listTemporaryResidences,
} from './temporaryStayApi.js';

describe('temporaryStayApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('listTemporaryResidences and listTemporaryAbsences preserve page=0, reject blank/negative/decimal IDs, and strip unknown params', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { data: { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 } },
    });

    await listTemporaryResidences({
      page: 0,
      size: '20',
      sort: ' fromDate,desc ',
      residentId: '15',
      householdId: '4',
      apartmentId: '9',
      status: 'ACTIVE',
      fromDate: ' 2026-03-01 ',
      toDate: ' 2026-06-01 ',
      keyword: ' Hai Phong ',
      unknownExtra: 'drop',
    });

    expect(getSpy).toHaveBeenNthCalledWith(1, '/api/admin/temporary-residences', {
      params: {
        page: 0,
        size: 20,
        sort: 'fromDate,desc',
        residentId: 15,
        householdId: 4,
        apartmentId: 9,
        status: 'ACTIVE',
        fromDate: '2026-03-01',
        toDate: '2026-06-01',
        keyword: 'Hai Phong',
      },
    });

    await listTemporaryAbsences({
      page: 0,
      residentId: '',
      householdId: '   ',
      apartmentId: '-2',
      keyword: '   ',
      status: null,
    });
    expect(getSpy).toHaveBeenNthCalledWith(2, '/api/admin/temporary-absences', {
      params: { page: 0 },
    });

    await listTemporaryAbsences({ page: 0, residentId: '1.5', householdId: 0, apartmentId: '2.9' });
    expect(getSpy).toHaveBeenNthCalledWith(3, '/api/admin/temporary-absences', {
      params: { page: 0 },
    });
  });

  it('createTemporaryResidence enforces strict 12-field whitelist for both NEW and EXISTING modes', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { data: { id: 10, status: 'ACTIVE' } },
    });

    await createTemporaryResidence({
      householdId: '6',
      fullName: '  Nguyễn Khách Mới  ',
      dateOfBirth: ' 1998-04-12 ',
      gender: 'FEMALE',
      identityNumber: '   ',
      phone: '',
      relationshipToHead: '   ',
      fromDate: ' 2026-03-01 ',
      toDate: ' 2026-06-01 ',
      permanentAddress: '  12 Lê Lợi, Hải Phòng  ',
      reason: '  Làm việc ngắn hạn  ',
      extraField: 'strip-me',
    });

    expect(postSpy).toHaveBeenNthCalledWith(1, '/api/admin/temporary-residences', {
      residentId: null,
      householdId: 6,
      fullName: 'Nguyễn Khách Mới',
      dateOfBirth: '1998-04-12',
      gender: 'FEMALE',
      identityNumber: null,
      phone: null,
      relationshipToHead: null,
      fromDate: '2026-03-01',
      toDate: '2026-06-01',
      permanentAddress: '12 Lê Lợi, Hải Phòng',
      reason: 'Làm việc ngắn hạn',
    });

    await createTemporaryResidence({
      residentId: '25',
      householdId: '7',
      fullName: 'Should Be Nulled',
      dateOfBirth: '1999-01-01',
      gender: 'MALE',
      identityNumber: '00112233',
      phone: '0900000000',
      relationshipToHead: '  Bạn ở nhờ  ',
      fromDate: ' 2026-07-01 ',
      toDate: ' 2026-09-01 ',
      permanentAddress: '  Hải Phòng  ',
      reason: '   ',
      extraField: 'drop',
    });

    expect(postSpy).toHaveBeenNthCalledWith(2, '/api/admin/temporary-residences', {
      residentId: 25,
      householdId: 7,
      fullName: null,
      dateOfBirth: null,
      gender: null,
      identityNumber: null,
      phone: null,
      relationshipToHead: 'Bạn ở nhờ',
      fromDate: '2026-07-01',
      toDate: '2026-09-01',
      permanentAddress: 'Hải Phòng',
      reason: null,
    });
  });

  it('endTemporaryResidence, cancelTemporaryResidence, and convertTemporaryResidenceToPermanent send exact endpoints and payloads', async () => {
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({
      data: { data: { id: 10, status: 'ENDED' } },
    });
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { data: { id: 10, status: 'ENDED' } },
    });

    const ended = await endTemporaryResidence(10);
    expect(putSpy).toHaveBeenNthCalledWith(1, '/api/admin/temporary-residences/10/end');
    expect(ended.status).toBe('ENDED');

    await cancelTemporaryResidence(11);
    expect(putSpy).toHaveBeenNthCalledWith(2, '/api/admin/temporary-residences/11/cancel');

    await convertTemporaryResidenceToPermanent(12, {
      relationshipToHead: '  Cháu  ',
      effectiveDate: ' 2026-08-01 ',
      reason: '   ',
      status: 'ACTIVE',
    });
    expect(postSpy).toHaveBeenCalledWith('/api/admin/temporary-residences/12/convert-permanent', {
      relationshipToHead: 'Cháu',
      effectiveDate: '2026-08-01',
      reason: null,
    });
  });

  it('createTemporaryAbsence, endTemporaryAbsence, and cancelTemporaryAbsence enforce strict 5-field whitelist', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { data: { id: 30, status: 'ACTIVE' } },
    });
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({
      data: { data: { id: 30, status: 'CANCELLED' } },
    });

    await createTemporaryAbsence({
      residentId: '18',
      fromDate: ' 2026-04-01 ',
      toDate: ' 2026-05-15 ',
      destination: '  Đà Nẵng  ',
      reason: '  Công tác  ',
      householdId: 99,
      extra: 'drop',
    });

    expect(postSpy).toHaveBeenCalledWith('/api/admin/temporary-absences', {
      residentId: 18,
      fromDate: '2026-04-01',
      toDate: '2026-05-15',
      destination: 'Đà Nẵng',
      reason: 'Công tác',
    });

    await endTemporaryAbsence(30);
    expect(putSpy).toHaveBeenNthCalledWith(1, '/api/admin/temporary-absences/30/end');

    await cancelTemporaryAbsence(30);
    expect(putSpy).toHaveBeenNthCalledWith(2, '/api/admin/temporary-absences/30/cancel');
  });
});
