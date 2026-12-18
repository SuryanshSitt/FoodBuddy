import { NavLink, Outlet } from 'react-router';

const navigation = [
  { label: 'Pantry', path: '/pantry' },
  { label: 'Recipes', path: '/recipes' },
  { label: 'Diary', path: '/diary' },
  { label: 'Scan', path: '/scan' },
  { label: 'Settings', path: '/settings' },
];

export function AppShell() {
  return (
    <>
      <a className="skip-link" href="#main-content">Skip to content</a>
      <header className="app-header">
        <div className="header-inner">
          <NavLink to="/" className="brand">FoodBuddy</NavLink>
          <nav aria-label="Main navigation" className="main-navigation">
            {navigation.map(({ label, path }) => (
              <NavLink key={path} to={path} className="nav-link">{label}</NavLink>
            ))}
          </nav>
        </div>
      </header>
      <main id="main-content" className="main-content" tabIndex={-1}>
        <Outlet />
      </main>
    </>
  );
}
