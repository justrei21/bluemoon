import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import ExportReportButton from './ExportReportButton.jsx';

const WAIT_OPTS = { timeout: 5000 };

function buttonByText(text) {
  return screen.getByText(text).closest('button');
}

describe('ExportReportButton', () => {
  let clickSpy;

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
          dispatchEvent: () => false,
        }),
      });
    }
  });

  beforeEach(() => {
    window.URL.createObjectURL = vi.fn(() => 'blob:mock-url');
    window.URL.revokeObjectURL = vi.fn();
    clickSpy = vi.spyOn(window.HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('calls onExport with xlsx and downloads the returned blob with the server filename', async () => {
    const blob = new Blob(['excel-bytes']);
    const onExport = vi.fn().mockResolvedValue({ blob, filename: 'danh-sach-nhan-khau.xlsx' });
    render(<ExportReportButton onExport={onExport} />);

    fireEvent.click(buttonByText('Xuất Excel'));

    await waitFor(() => expect(clickSpy).toHaveBeenCalledTimes(1), WAIT_OPTS);
    expect(onExport).toHaveBeenCalledWith('xlsx');
    expect(window.URL.createObjectURL).toHaveBeenCalledWith(blob);
    expect(window.URL.revokeObjectURL).toHaveBeenCalledWith('blob:mock-url');
    const anchor = clickSpy.mock.contexts[0];
    expect(anchor.download).toBe('danh-sach-nhan-khau.xlsx');
  });

  it('calls onExport with pdf when the PDF button is clicked', async () => {
    const onExport = vi.fn().mockResolvedValue({ blob: new Blob(['pdf']), filename: 'bao-cao.pdf' });
    render(<ExportReportButton onExport={onExport} />);

    fireEvent.click(buttonByText('Xuất PDF'));

    await waitFor(() => expect(onExport).toHaveBeenCalledWith('pdf'), WAIT_OPTS);
    await waitFor(() => expect(clickSpy).toHaveBeenCalledTimes(1), WAIT_OPTS);
  });

  it('shows the server error message parsed from a JSON blob body and does not download', async () => {
    const errorBlob = new Blob([JSON.stringify({ success: false, error: { message: 'Access denied' } })], {
      type: 'application/json',
    });
    const onExport = vi.fn().mockRejectedValue({ response: { status: 403, data: errorBlob } });
    render(<ExportReportButton onExport={onExport} />);

    fireEvent.click(buttonByText('Xuất Excel'));

    await waitFor(() => expect(document.body.textContent).toContain('Access denied'), WAIT_OPTS);
    expect(clickSpy).not.toHaveBeenCalled();
    expect(window.URL.createObjectURL).not.toHaveBeenCalled();
  });

  it('disables both buttons when disabled', () => {
    render(<ExportReportButton onExport={vi.fn()} disabled />);
    expect(buttonByText('Xuất Excel').disabled).toBe(true);
    expect(buttonByText('Xuất PDF').disabled).toBe(true);
  });
});
