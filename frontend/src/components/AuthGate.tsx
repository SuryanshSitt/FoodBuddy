import { Navigate, Outlet } from 'react-router';
import { useAuth } from './AuthProvider';

export function AuthGate() {
  const { account, loading, error, retry } = useAuth();

  if (loading) return <main className="main-content"><p role="status">Loading FoodBuddy…</p></main>;
  if (error) return (
    <main className="main-content">
      <p role="alert" className="form-error">{error}</p>
      <button className="button" onClick={retry}>Try again</button>
    </main>
  );
  return account ? <Outlet /> : <Navigate to="/sign-in" replace />;
}

export function HouseholdGate() {
  const { account } = useAuth();
  return account?.household ? <Outlet /> : <Navigate to="/settings" replace />;
}
