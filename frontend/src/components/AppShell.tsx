import { NavLink, Outlet } from 'react-router';
import { BookOpen, CookingPot, NotebookPen, ScanBarcode, Settings, ShoppingBasket, House } from 'lucide-react';
import { useAuth } from './AuthProvider';

const navigation = [
  { label: 'Pantry', path: '/pantry', icon: ShoppingBasket },
  { label: 'Recipes', path: '/recipes', icon: BookOpen },
  { label: 'Diary', path: '/diary', icon: NotebookPen },
  { label: 'Scan', path: '/scan', icon: ScanBarcode },
  { label: 'Settings', path: '/settings', icon: Settings },
];

export function AppShell() {
  const { account } = useAuth();
  return (
    <>
      <a className="skip-link" href="#main-content">Skip to content</a>
      <header className="app-header">
        <div className="header-inner">
          <NavLink to="/" className="brand"><CookingPot aria-hidden="true" />FoodBuddy</NavLink>
          <nav aria-label="Main navigation" className="main-navigation">
            {navigation.map(({ label, path, icon: Icon }) => (
              <NavLink key={path} to={path} className="nav-link"><Icon size={19} aria-hidden="true" />{label}</NavLink>
            ))}
          </nav>
          {account?.household && <NavLink to="/settings" className="household-link" aria-label={`Household settings for ${account.household.name}`}>
            <House size={18} aria-hidden="true" /><span>{account.household.name}</span>
          </NavLink>}
        </div>
      </header>
      <main id="main-content" className="main-content" tabIndex={-1}>
        <Outlet />
      </main>
    </>
  );
}
