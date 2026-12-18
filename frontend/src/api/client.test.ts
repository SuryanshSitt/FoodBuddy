import { afterEach, describe, expect, it, vi } from 'vitest';
import { apiRequest, ApiError } from './client';

afterEach(() => vi.unstubAllGlobals());

describe('API client', () => {
  it('returns parsed JSON and sends a JSON request body', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response('{"token":"csrf-token","headerName":"X-CSRF-TOKEN"}'))
      .mockResolvedValueOnce(new Response('{"id":1}', { status: 201 }));
    vi.stubGlobal('fetch', fetchMock);

    await expect(apiRequest<{ id: number }>('/api/ingredients', {
      method: 'POST', json: { name: 'Rice' },
    })).resolves.toEqual({ id: 1 });

    expect(fetchMock).toHaveBeenCalledWith('/api/ingredients', expect.objectContaining({
      method: 'POST', credentials: 'same-origin', body: '{"name":"Rice"}',
    }));
    expect(fetchMock.mock.calls[1][1].headers.get('X-CSRF-TOKEN')).toBe('csrf-token');
  });

  it('preserves structured errors and request IDs', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      detail: 'Check the submitted fields.',
      fieldErrors: [{ field: 'name', message: 'must not be blank' }],
    }), { status: 400, headers: { 'X-Request-ID': 'request-123' } })));

    const request = apiRequest('/api/ingredients');
    await expect(request).rejects.toBeInstanceOf(ApiError);
    await expect(request).rejects.toMatchObject({
      message: 'Check the submitted fields.', status: 400,
      problem: { requestId: 'request-123', fieldErrors: [{ field: 'name', message: 'must not be blank' }] },
    });
  });

  it('handles empty successful responses', async () => {
    vi.stubGlobal('fetch', vi.fn()
      .mockResolvedValueOnce(new Response('{"token":"csrf-token","headerName":"X-CSRF-TOKEN"}'))
      .mockResolvedValueOnce(new Response(null, { status: 204 })));
    await expect(apiRequest<void>('/api/ingredients/1', { method: 'DELETE' })).resolves.toBeUndefined();
  });
});
