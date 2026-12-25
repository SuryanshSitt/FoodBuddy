import { useEffect, useState, type FormEvent } from 'react';
import { Navigate } from 'react-router';
import { CookingPot } from 'lucide-react';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import { useAuth } from '../components/AuthProvider';

export function SignInPage() {
  const { account, loading, refresh } = useAuth();
  const [registering, setRegistering] = useState(false);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  useEffect(() => {
    document.title = `${registering ? 'Create account' : 'Sign in'} | FoodBuddy`;
  }, [registering]);

  if (loading) return <main className="main-content"><p role="status">Loading FoodBuddy…</p></main>;
  if (account) return <Navigate to={account.household ? '/pantry' : '/settings'} replace />;

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setFeedback(null);
    try {
      if (registering) {
        await apiRequest('/api/auth/register', { method: 'POST', json: { email: email.trim(), password } });
        setRegistering(false);
        setPassword('');
        setFeedback('Account created. Sign in to continue.');
      } else {
        await apiRequest('/api/auth/login', { method: 'POST', body: new URLSearchParams({ email: email.trim(), password }) });
        await refresh();
      }
    } catch (reason) {
      setError(!registering && reason instanceof ApiError && reason.status === 401
        ? `Invalid email or password.${reason.problem.requestId ? ` (Request ID: ${reason.problem.requestId})` : ''}`
        : describeApiError(reason));
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="auth-page">
      <div className="auth-card">
        <p className="brand auth-brand"><CookingPot aria-hidden="true" />FoodBuddy</p>
        <h1>{registering ? 'Create your account' : 'Sign in'}</h1>
        {feedback && <p role="status" className="form-success">{feedback}</p>}
        {error && <p role="alert" className="form-error">{error}</p>}
        <form className="form" onSubmit={submit}>
          <label>Email
            <input type="email" autoComplete="email" value={email} maxLength={254} required onChange={event => setEmail(event.target.value)} />
          </label>
          <label>Password
            <input type="password" autoComplete={registering ? 'new-password' : 'current-password'} value={password}
              minLength={registering ? 15 : undefined} maxLength={128} required onChange={event => setPassword(event.target.value)} />
          </label>
          {registering && <p className="field-hint">Use at least 15 characters.</p>}
          <button className="button" disabled={busy} type="submit">
            {busy ? 'Please wait…' : registering ? 'Create account' : 'Sign in'}
          </button>
        </form>
        <button type="button" className="text-button" disabled={busy} onClick={() => {
          setRegistering(value => !value);
          setError(null);
          setFeedback(null);
          setPassword('');
        }}>
          {registering ? 'Already have an account? Sign in' : 'Create an account'}
        </button>
      </div>
    </main>
  );
}
