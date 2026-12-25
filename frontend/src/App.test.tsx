import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';

const signedInAccount = {
  id: 1, email: 'owner@example.com', household: { id: 1, name: 'Home', timezone: 'UTC', role: 'OWNER' },
};

function jsonResponse(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status, headers: { 'Content-Type': 'application/json' } });
}

afterEach(() => vi.unstubAllGlobals());

describe('application shell', () => {
  it('provides navigation and opens Scan from the default Pantry page', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation((path: string) => Promise.resolve(
      jsonResponse(path.startsWith('/api/stock') ? { items: [], page: 0, totalPages: 0, totalElements: 0, businessDate: '2026-12-21' } : signedInAccount),
    )));
    render(<MemoryRouter initialEntries={['/']}><App /></MemoryRouter>);

    expect(await screen.findByRole('heading', { name: 'Pantry' })).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Main navigation' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('link', { name: 'Scan' }));

    expect(screen.getByRole('heading', { name: 'Barcode scanning is coming soon.' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Scan' })).toHaveAttribute('aria-current', 'page');
  });

  it('opens Scan directly and offers a keyboard skip link', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(() => Promise.resolve(jsonResponse(signedInAccount))));
    render(<MemoryRouter initialEntries={['/scan']}><App /></MemoryRouter>);

    expect(await screen.findByRole('heading', { name: 'Barcode scanning is coming soon.' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Skip to content' })).toHaveAttribute('href', '#main-content');
    expect(screen.getByRole('main')).toHaveAttribute('id', 'main-content');
  });

  it('redirects an anonymous visitor to sign in', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse({}, 401)));
    render(<MemoryRouter initialEntries={['/pantry']}><App /></MemoryRouter>);

    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
  });

  it('signs in and creates a household for a new account', async () => {
    let authenticated = false;
    let householdCreated = false;
    const details = {
      ...signedInAccount.household, joinId: 'random-join-id',
      members: [{ profileId: 1, email: 'owner@example.com', role: 'OWNER' }],
    };
    const fetchMock = vi.fn().mockImplementation(async (path: string) => {
      if (path === '/api/auth/me') {
        return authenticated
          ? jsonResponse({ ...signedInAccount, household: householdCreated ? signedInAccount.household : null })
          : jsonResponse({}, 401);
      }
      if (path === '/api/auth/csrf') return jsonResponse({ token: 'test-token', headerName: 'X-CSRF-TOKEN' });
      if (path === '/api/auth/login') { authenticated = true; return new Response(null, { status: 204 }); }
      if (path === '/api/households') { householdCreated = true; return jsonResponse(details, 201); }
      if (path === '/api/households/1') return jsonResponse(details);
      if (path.startsWith('/api/profiles/me')) return jsonResponse({ id: 1, email: signedInAccount.email,
        today: '2026-12-22', date: '2026-12-22', goals: null, goalHistory: [] });
      throw new Error(`Unexpected request: ${path}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter initialEntries={['/']}><App /></MemoryRouter>);

    await screen.findByRole('heading', { name: 'Sign in' });
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'owner@example.com' } });
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'a long test password' } });
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Create a household' })).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Household name'), { target: { value: 'Home' } });
    fireEvent.click(screen.getByRole('button', { name: 'Create household' }));
    expect(await screen.findByRole('heading', { name: 'Home' })).toBeInTheDocument();
    expect(screen.getByText('random-join-id')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Regenerate join ID' })).toBeInTheDocument();
  });
});
