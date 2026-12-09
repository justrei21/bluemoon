import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as userApi from '../../../api/userApi.js';
import { setAuthSession } from '../../../utils/authStorage.js';
import UserManagementPage from './UserManagementPage.jsx';

function toBase64Url(obj) {
  return btoa(JSON.stringify(obj)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function createFakeAdminJwt(id = 1) {
  const header = toBase64Url({ alg: 'HS256', typ: 'JWT' });
  const body = toBase64Url({
    sub: String(id),
    role: 'ADMIN',
    tv: 0,
    exp: Math.floor(Date.now() / 1000) + 3600,
  });
  return `${header}.${body}.sig`;
}

function getButtonByText(container, text) {
  const buttons = Array.from(container.querySelectorAll('button'));
  const found = buttons.find((btn) => btn.textContent.replace(/\s+/g, ' ').trim() === text);
  if (!found) {
    throw new Error(`Button "${text}" not found`);
  }
  return found;
}

function makeUser(id, username, fullName, role, status, overrides = {}) {
  return {
    id,
    username,
    fullName,
    email: `${username}@bluemoon.local`,
    phone: `090000000${id}`,
    role,
    status,
    tokenVersion: 0,
    residentId: null,
    residentName: null,
    householdId: null,
    apartmentCode: null,
    createdAt: '2026-12-01T08:00:00Z',
    updatedAt: '2026-12-01T08:00:00Z',
    ...overrides,
  };
}

const SAMPLE_USERS = [
  makeUser(1, 'admin_self', 'Quản Trị Hiện Tại', 'ADMIN', 'ACTIVE'),
  makeUser(2, 'admin_other', 'Quản Trị Khác', 'ADMIN', 'ACTIVE'),
  makeUser(3, 'cu_dan_cho', 'Đặng Chờ Duyệt', 'USER', 'PENDING'),
  makeUser(4, 'cu_dan_khoa', 'Lê Bị Khóa', 'USER', 'LOCKED', {
    tokenVersion: 1,
    residentId: 12,
    residentName: 'Lê Bị Khóa',
    householdId: 3,
    apartmentCode: 'T06-01',
  }),
];

describe('UserManagementPage', () => {
  beforeAll(() => {
    if (typeof window.matchMedia !== 'function') {
      Object.defineProperty(window, 'matchMedia', {
        writable: true,
        value: (query) => ({
          matches: false, media: query, onchange: null,
          addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
          dispatchEvent() { return false; },
        }),
      });
    }
    if (typeof globalThis.ResizeObserver !== 'function') {
      globalThis.ResizeObserver = class ResizeObserver { observe() {} unobserve() {} disconnect() {} };
    }
    const origGetComputedStyle = window.getComputedStyle.bind(window);
    window.getComputedStyle = (elt) => origGetComputedStyle(elt);
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('loads user list, paginates to page=1, and resets page=0 when filtering', async () => {
    setAuthSession(createFakeAdminJwt(1), { id: 1, username: 'admin_self', role: 'ADMIN' });
    const listSpy = vi.spyOn(userApi, 'listUsers').mockResolvedValue({
      items: SAMPLE_USERS,
      page: 0,
      size: 20,
      totalItems: 25,
      totalPages: 2,
    });

    render(<UserManagementPage />);
    await waitFor(() => {
      expect(screen.queryByText('admin_self')).not.toBeNull();
    });
    expect(listSpy).toHaveBeenCalledWith(
      expect.objectContaining({ page: 0, size: 20, sort: 'createdAt,desc' }),
    );

    fireEvent.click(screen.getByTitle('2'));
    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 }));
    });

    fireEvent.change(screen.getByPlaceholderText('Tên đăng nhập, họ tên, email'), {
      target: { value: 'cu_dan' },
    });
    fireEvent.click(getButtonByText(document, 'Lọc'));
    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({ page: 0, keyword: 'cu_dan' }),
      );
    });
  }, 15000);

  it('disables Lock on current admin row and shows last-active-admin 400 BUSINESS_RULE error', async () => {
    setAuthSession(createFakeAdminJwt(1), { id: 1, username: 'admin_self', role: 'ADMIN' });
    vi.spyOn(userApi, 'listUsers').mockResolvedValue({
      items: SAMPLE_USERS,
      page: 0,
      size: 20,
      totalItems: 4,
      totalPages: 1,
    });
    const lockSpy = vi.spyOn(userApi, 'lockUser').mockRejectedValueOnce({
      response: {
        status: 400,
        data: { error: { code: 'BUSINESS_RULE', message: 'Cannot lock the last active admin account' } },
      },
    });

    render(<UserManagementPage />);
    await waitFor(() => {
      expect(screen.queryByText('admin_self')).not.toBeNull();
    });

    const selfRow = screen.getByText('admin_self').closest('tr');
    expect(getButtonByText(selfRow, 'Khóa').disabled).toBe(true);

    const otherRow = screen.getByText('admin_other').closest('tr');
    fireEvent.click(getButtonByText(otherRow, 'Khóa'));

    const reasonInput = await screen.findByPlaceholderText(/Nhập lý do ghi nhận/i);
    fireEvent.change(reasonInput, { target: { value: 'Tạm khóa kiểm tra' } });
    fireEvent.click(getButtonByText(document, 'Khóa tài khoản'));

    await waitFor(() => {
      expect(
        screen.queryByText(/Không thể khóa tài khoản Ban quản trị \(ADMIN\) đang hoạt động cuối cùng/i),
      ).not.toBeNull();
    });
    expect(lockSpy).toHaveBeenCalledWith(2, 'Tạm khóa kiểm tra');
  }, 15000);

  it('approves, rejects, links resident, unlocks LOCKED user, and views user detail modal', async () => {
    setAuthSession(createFakeAdminJwt(1), { id: 1, username: 'admin_self', role: 'ADMIN' });
    vi.spyOn(userApi, 'listUsers').mockResolvedValue({
      items: SAMPLE_USERS,
      page: 0,
      size: 20,
      totalItems: 4,
      totalPages: 1,
    });
    const approveSpy = vi.spyOn(userApi, 'approveUser').mockResolvedValue({ id: 3, status: 'ACTIVE' });
    const rejectSpy = vi.spyOn(userApi, 'rejectUser').mockResolvedValue({ id: 3, status: 'REJECTED' });
    const linkSpy = vi.spyOn(userApi, 'linkResident').mockResolvedValue({ id: 2, residentId: 22 });
    const unlockSpy = vi.spyOn(userApi, 'unlockUser').mockResolvedValue({ id: 4, status: 'ACTIVE' });
    const detailSpy = vi.spyOn(userApi, 'getUserById').mockResolvedValue(SAMPLE_USERS[3]);

    render(<UserManagementPage />);
    await waitFor(() => {
      expect(screen.queryByText('cu_dan_cho')).not.toBeNull();
    });

    const pendingRow = screen.getByText('cu_dan_cho').closest('tr');
    fireEvent.click(getButtonByText(pendingRow, 'Duyệt'));
    const residentInput = await screen.findByPlaceholderText(/Nhập ID nhân khẩu/i);
    fireEvent.change(residentInput, { target: { value: '15' } });
    fireEvent.blur(residentInput);
    fireEvent.click(getButtonByText(document, 'Duyệt tài khoản'));
    await waitFor(() => {
      expect(approveSpy).toHaveBeenCalledWith(3, 15);
    });

    fireEvent.click(getButtonByText(pendingRow, 'Từ chối'));
    const rejectReason = await screen.findByPlaceholderText(/Nhập lý do ghi nhận/i);
    fireEvent.change(rejectReason, { target: { value: 'Sai thông tin căn hộ' } });
    fireEvent.click(getButtonByText(document, 'Xác nhận từ chối'));
    await waitFor(() => {
      expect(rejectSpy).toHaveBeenCalledWith(3, 'Sai thông tin căn hộ');
    });

    const otherRow = screen.getByText('admin_other').closest('tr');
    fireEvent.click(getButtonByText(otherRow, 'Liên kết'));
    const linkInput = await screen.findByPlaceholderText(/Nhập ID nhân khẩu/i);
    fireEvent.change(linkInput, { target: { value: '22' } });
    fireEvent.blur(linkInput);
    fireEvent.click(getButtonByText(document, 'Lưu liên kết'));
    await waitFor(() => {
      expect(linkSpy).toHaveBeenCalledWith(2, 22);
    });

    const lockedRow = screen.getByText('cu_dan_khoa').closest('tr');
    fireEvent.click(getButtonByText(lockedRow, 'Mở khóa'));
    let confirmBtn = null;
    await waitFor(() => {
      confirmBtn = document.querySelector('.ant-popconfirm-buttons .ant-btn-primary');
      expect(confirmBtn).not.toBeNull();
    });
    fireEvent.click(confirmBtn);
    await waitFor(() => {
      expect(unlockSpy).toHaveBeenCalledWith(4);
    });

    fireEvent.click(getButtonByText(lockedRow, 'Chi tiết'));
    await waitFor(() => {
      expect(detailSpy).toHaveBeenCalledWith(4);
      expect(screen.queryByText('Phiên bản Token (tokenVersion)')).not.toBeNull();
    });
  }, 15000);

  it('creates ADMIN without confirmPassword and displays 400 VALIDATION_ERROR and 409 CONFLICT', async () => {
    setAuthSession(createFakeAdminJwt(1), { id: 1, username: 'admin_self', role: 'ADMIN' });
    vi.spyOn(userApi, 'listUsers').mockResolvedValue({
      items: SAMPLE_USERS,
      page: 0,
      size: 20,
      totalItems: 4,
      totalPages: 1,
    });
    const createSpy = vi
      .spyOn(userApi, 'createAdmin')
      .mockRejectedValueOnce({
        response: {
          status: 400,
          data: {
            error: {
              code: 'VALIDATION_ERROR',
              message: 'Validation failed',
              fields: { email: 'must be a well-formed email address' },
            },
          },
        },
      })
      .mockRejectedValueOnce({
        response: {
          status: 409,
          data: { error: { code: 'CONFLICT', message: 'Username already exists' } },
        },
      })
      .mockResolvedValueOnce({ id: 9, username: 'admin_new', role: 'ADMIN', status: 'ACTIVE' });

    render(<UserManagementPage />);
    await waitFor(() => {
      expect(screen.queryByText('admin_self')).not.toBeNull();
    });

    fireEvent.click(getButtonByText(document, 'Tạo tài khoản Quản trị'));
    let dialog = null;
    await waitFor(() => {
      dialog = document.querySelector('.ant-modal-content');
      expect(dialog).not.toBeNull();
    });
    fireEvent.change(within(dialog).getByLabelText('Tên đăng nhập'), { target: { value: 'admin_new' } });
    fireEvent.change(within(dialog).getByLabelText('Họ và tên'), { target: { value: 'Admin Mới' } });
    fireEvent.change(within(dialog).getByLabelText('Email'), { target: { value: 'admin_new@bluemoon.local' } });
    fireEvent.change(within(dialog).getByLabelText('Số điện thoại'), { target: { value: '0912345678' } });
    fireEvent.change(within(dialog).getByLabelText('Mật khẩu khởi tạo'), { target: { value: 'Secret123!' } });
    fireEvent.change(within(dialog).getByLabelText('Xác nhận mật khẩu'), { target: { value: 'Secret123!' } });

    const waitOpts = { timeout: 5000 };
    fireEvent.click(getButtonByText(dialog, 'Tạo tài khoản'));
    await waitFor(() => expect(within(dialog).queryByText('Email không đúng định dạng.')).not.toBeNull(), waitOpts);

    fireEvent.click(getButtonByText(dialog, 'Tạo tài khoản'));
    await waitFor(() => expect(within(dialog).getAllByText(/Tên đăng nhập đã tồn tại/i).length).toBeGreaterThan(0), waitOpts);

    fireEvent.click(getButtonByText(dialog, 'Tạo tài khoản'));
    await waitFor(() => expect(screen.queryByText(/Đã tạo tài khoản Quản trị "admin_new" thành công/i)).not.toBeNull(), waitOpts);

    expect(createSpy).toHaveBeenCalledTimes(3);
    expect('confirmPassword' in createSpy.mock.calls[2][0]).toBe(false);
  }, 15000);
});
