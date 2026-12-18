import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';
import { App } from './App';

describe('application shell', () => {
  it('provides navigation and opens Scan from the default Pantry page', () => {
    render(<MemoryRouter initialEntries={['/']}><App /></MemoryRouter>);

    expect(screen.getByRole('heading', { name: 'Pantry' })).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Main navigation' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('link', { name: 'Scan' }));

    expect(screen.getByRole('heading', { name: 'Barcode scanning is coming soon.' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Scan' })).toHaveAttribute('aria-current', 'page');
  });

  it('opens Scan directly and offers a keyboard skip link', () => {
    render(<MemoryRouter initialEntries={['/scan']}><App /></MemoryRouter>);

    expect(screen.getByRole('heading', { name: 'Barcode scanning is coming soon.' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Skip to content' })).toHaveAttribute('href', '#main-content');
    expect(screen.getByRole('main')).toHaveAttribute('id', 'main-content');
  });
});
