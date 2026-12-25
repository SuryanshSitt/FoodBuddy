import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import { apiRequest, ApiError, describeApiError } from '../api/client';
import type { Account } from '../api/account';

interface AuthContextValue {
  account: Account | null;
  loading: boolean;
  error: string | null;
  refresh: () => Promise<void>;
  retry: () => void;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

async function fetchAccount(signal?: AbortSignal): Promise<Account | null> {
  try {
    return await apiRequest<Account>('/api/auth/me', { signal }) ?? null;
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null;
    throw error;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [account, setAccount] = useState<Account | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    fetchAccount(controller.signal)
      .then(value => { if (!controller.signal.aborted) setAccount(value); })
      .catch(reason => { if (!controller.signal.aborted) setError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [attempt]);

  async function refresh() {
    setAccount(await fetchAccount());
  }

  async function signOut() {
    await apiRequest<void>('/api/auth/logout', { method: 'POST' });
    setAccount(null);
  }

  return (
    <AuthContext.Provider value={{ account, loading, error, refresh, retry: () => setAttempt(value => value + 1), signOut }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const auth = useContext(AuthContext);
  if (!auth) throw new Error('AuthProvider is required.');
  return auth;
}
