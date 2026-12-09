import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import dayjs from 'dayjs';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as auditApi from '../../../api/auditApi.js';
import AuditLogPage from './AuditLogPage.jsx';

const SAMPLE_LOGS = [
  {
    id: 101,
    actorUserId: 1,
    actorUsername: 'admin_root',
    action: 'USER_APPROVE',
    entityType: 'USER',
    entityId: 12,
    detail: { username: 'cu_dan_01', previousStatus: 'PENDING', newStatus: 'ACTIVE' },
    createdAt: '2026-12-08T08:30:00Z',
  },
  {
    id: 102,
    actorUserId: null,
    actorUsername: null,
    action: 'SYSTEM_BILLING_CHECK',
    entityType: 'SYSTEM',
    entityId: null,
    detail: null,
    createdAt: '2026-12-08T09:00:00Z',
  },
];

function getButtonByText(container, text) {
  const buttons = Array.from(container.querySelectorAll('button'));
  const found = buttons.find((btn) => btn.textContent.replace(/\s+/g, ' ').trim() === text);
  if (!found) {
    throw new Error(`Button "${text}" not found`);
  }
  return found;
}

async function pickDateInCurrentMonth(inputElement, dateStr) {
  fireEvent.mouseDown(inputElement);
  fireEvent.click(inputElement);
  let targetCell = null;
  await waitFor(() => {
    targetCell = document.querySelector(
      `.ant-picker-dropdown:not(.ant-picker-dropdown-hidden) .ant-picker-cell[title="${dateStr}"]`,
    );
    expect(targetCell).not.toBeNull();
  });
  fireEvent.click(targetCell);
}

describe('AuditLogPage', () => {
  beforeAll(() => {
    if (typeof window.matchMedia !== 'function') {
      Object.defineProperty(window, 'matchMedia', {
        writable: true,
        value: (query) => ({
          matches: false,
          media: query,
          onchange: null,
          addListener() {},
          removeListener() {},
          addEventListener() {},
          removeEventListener() {},
          dispatchEvent() {
            return false;
          },
        }),
      });
    }
    if (typeof globalThis.ResizeObserver !== 'function') {
      globalThis.ResizeObserver = class ResizeObserver {
        observe() {}
        unobserve() {}
        disconnect() {}
      };
    }
    const origGetComputedStyle = window.getComputedStyle.bind(window);
    window.getComputedStyle = (elt) => origGetComputedStyle(elt);
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('renders actorUsername, System tag when actorUserId is null, and null-safe entityId', async () => {
    vi.spyOn(auditApi, 'listAuditLogs').mockResolvedValue({
      items: SAMPLE_LOGS,
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    });

    render(<AuditLogPage />);

    await waitFor(() => {
      expect(screen.queryByText('admin_root')).not.toBeNull();
    });
    expect(screen.queryByText('Hệ thống')).not.toBeNull();
    expect(screen.queryByText('USER #12')).not.toBeNull();
    expect(screen.queryByText('SYSTEM')).not.toBeNull();
    expect(screen.queryByText('SYSTEM #null')).toBeNull();
  }, 15000);

  it('blocks toDate < fromDate on client without calling API', async () => {
    const listSpy = vi.spyOn(auditApi, 'listAuditLogs').mockResolvedValue({
      items: SAMPLE_LOGS,
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    });

    render(<AuditLogPage />);
    await waitFor(() => {
      expect(listSpy).toHaveBeenCalledTimes(1);
    });

    const earlyDate = dayjs().date(5).format('YYYY-MM-DD');
    const lateDate = dayjs().date(15).format('YYYY-MM-DD');
    const dateInputs = screen.getAllByPlaceholderText('YYYY-MM-DD');

    await pickDateInCurrentMonth(dateInputs[0], lateDate);
    await pickDateInCurrentMonth(dateInputs[1], earlyDate);
    fireEvent.click(getButtonByText(document, 'Lọc'));

    await waitFor(() => {
      expect(
        screen.queryByText('Ngày kết thúc không được nhỏ hơn ngày bắt đầu.'),
      ).not.toBeNull();
    });
    expect(listSpy).toHaveBeenCalledTimes(1);
  }, 20000);

  it('filters by action and YYYY-MM-DD dates and resets page to 0', async () => {
    const listSpy = vi.spyOn(auditApi, 'listAuditLogs').mockResolvedValue({
      items: SAMPLE_LOGS,
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    });

    render(<AuditLogPage />);
    await waitFor(() => {
      expect(listSpy).toHaveBeenCalledTimes(1);
    });

    const earlyDate = dayjs().date(5).format('YYYY-MM-DD');
    const lateDate = dayjs().date(15).format('YYYY-MM-DD');

    fireEvent.change(screen.getByLabelText('Hành động', { selector: 'input' }), {
      target: { value: 'USER_APPROVE' },
    });

    const dateInputs = screen.getAllByPlaceholderText('YYYY-MM-DD');
    await pickDateInCurrentMonth(dateInputs[0], earlyDate);
    await pickDateInCurrentMonth(dateInputs[1], lateDate);
    fireEvent.click(getButtonByText(document, 'Lọc'));

    await waitFor(() => {
      expect(listSpy).toHaveBeenCalledTimes(2);
    });
    expect(listSpy).toHaveBeenLastCalledWith(
      expect.objectContaining({
        page: 0,
        action: 'USER_APPROVE',
        fromDate: earlyDate,
        toDate: lateDate,
      }),
    );
  }, 20000);

  it('opens AuditDetailModal safely for both JSON object detail and null detail', async () => {
    vi.spyOn(auditApi, 'listAuditLogs').mockResolvedValue({
      items: SAMPLE_LOGS,
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    });

    render(<AuditLogPage />);
    await waitFor(() => {
      expect(screen.queryByText('admin_root')).not.toBeNull();
    });

    const row1 = screen.getByText('admin_root').closest('tr');
    fireEvent.click(getButtonByText(row1, 'Xem'));

    let modal1 = null;
    await waitFor(() => {
      modal1 = document.querySelector('.ant-modal-content');
      expect(modal1).not.toBeNull();
      expect(modal1.textContent).toContain('"previousStatus": "PENDING"');
      expect(modal1.textContent).toContain('"newStatus": "ACTIVE"');
    });

    fireEvent.click(getButtonByText(modal1, 'Đóng'));

    const row2 = screen.getByText('SYSTEM_BILLING_CHECK').closest('tr');
    fireEvent.click(getButtonByText(row2, 'Xem'));

    await waitFor(() => {
      expect(screen.queryByText('Không có chi tiết bổ sung.')).not.toBeNull();
    });
  }, 15000);
});
