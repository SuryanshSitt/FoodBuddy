import { useEffect, useState, type FormEvent } from 'react';
import type { Account, HouseholdDetails } from '../api/account';
import { apiRequest, describeApiError } from '../api/client';
import { useAuth } from '../components/AuthProvider';
import { useSearchParams } from 'react-router';
import { NutrientGoalsPanel } from '../components/NutrientGoalsPanel';

function HouseholdSetup() {
  const { refresh } = useAuth();
  const [joining, setJoining] = useState(false);
  const [name, setName] = useState('');
  const [timezone, setTimezone] = useState(Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC');
  const [joinId, setJoinId] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setBusy(true);
    try {
      if (joining) {
        await apiRequest('/api/households/join', { method: 'POST', json: { joinId: joinId.trim() } });
      } else {
        await apiRequest('/api/households', { method: 'POST', json: { name: name.trim(), timezone: timezone.trim() } });
      }
      await refresh();
    } catch (reason) {
      setError(describeApiError(reason));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="settings-panel narrow-panel">
      <h2>{joining ? 'Join a household' : 'Create a household'}</h2>
      {error && <p role="alert" className="form-error">{error}</p>}
      <form className="form" onSubmit={submit}>
        {joining ? (
          <label>Household join ID
            <input value={joinId} maxLength={36} required onChange={event => setJoinId(event.target.value)} />
          </label>
        ) : (
          <>
            <label>Household name
              <input value={name} maxLength={100} required onChange={event => setName(event.target.value)} />
            </label>
            <label>Timezone
              <input value={timezone} maxLength={100} required onChange={event => setTimezone(event.target.value)} />
            </label>
          </>
        )}
        <button className="button" disabled={busy} type="submit">
          {busy ? 'Please wait…' : joining ? 'Join household' : 'Create household'}
        </button>
      </form>
      <button className="text-button" disabled={busy} type="button" onClick={() => {
        setJoining(value => !value);
        setError(null);
      }}>{joining ? 'Create a household instead' : 'Join an existing household'}</button>
    </section>
  );
}

function HouseholdPanel({ account }: { account: Account }) {
  const { refresh } = useAuth();
  const id = account.household!.id;
  const [details, setDetails] = useState<HouseholdDetails | null>(null);
  const [timezone, setTimezone] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const base = `/api/households/${id}`;

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    apiRequest<HouseholdDetails>(base, { signal: controller.signal })
      .then(value => {
        if (controller.signal.aborted || !value) return;
        setDetails(value);
        setTimezone(value.timezone);
      })
      .catch(reason => { if (!controller.signal.aborted) setError(describeApiError(reason)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [base, attempt]);

  async function change(action: () => Promise<void>, message: string) {
    setBusy(true);
    setError(null);
    setFeedback(null);
    try {
      await action();
      setFeedback(message);
    } catch (reason) {
      setError(describeApiError(reason));
      // A household owner can remove this account while its settings page is open.
      try { await refresh(); } catch { /* Preserve the original error. */ }
    } finally {
      setBusy(false);
    }
  }

  if (loading) return <section className="settings-panel"><p role="status">Loading household…</p></section>;
  if (!details) return (
    <section className="settings-panel">
      {error && <p role="alert" className="form-error">{error}</p>}
      <button className="button" onClick={() => setAttempt(value => value + 1)}>Try again</button>
    </section>
  );

  const owner = details.role === 'OWNER';
  return (
    <section className="settings-panel">
      <div className="panel-heading">
        <h2>{details.name}</h2>
        <span className="role-label">{owner ? 'Owner' : 'Member'}</span>
      </div>
      {error && <p role="alert" className="form-error">{error}</p>}
      {feedback && <p role="status" className="form-success">{feedback}</p>}
      {owner ? (
        <>
          <div className="settings-section">
            <h3>Household join ID</h3>
            <p className="join-id">{details.joinId}</p>
            <button className="button secondary-button" disabled={busy} onClick={() => {
              if (!window.confirm('Regenerate the join ID? The previous ID will stop working.')) return;
              void change(async () => {
                const updated = await apiRequest<HouseholdDetails>(`${base}/regenerate-join-id`, { method: 'POST' });
                if (updated) setDetails(updated);
              }, 'Join ID regenerated.');
            }}>Regenerate join ID</button>
          </div>
          <form className="form settings-section" onSubmit={event => {
            event.preventDefault();
            void change(async () => {
              const updated = await apiRequest<HouseholdDetails>(`${base}/timezone`, { method: 'PATCH', json: { timezone: timezone.trim() } });
              if (updated) { setDetails(updated); setTimezone(updated.timezone); }
              await refresh();
            }, 'Timezone updated.');
          }}>
            <label>Timezone
              <input value={timezone} maxLength={100} required onChange={event => setTimezone(event.target.value)} />
            </label>
            <button type="submit" className="button" disabled={busy}>Save timezone</button>
          </form>
        </>
      ) : <p className="field-hint">Timezone: {details.timezone}</p>}
      <div className="settings-section">
        <h3>Members</h3>
        <ul className="member-list">
          {details.members.map(member => (
            <li key={member.profileId}>
              <div className="member-identity"><span>{member.email}</span><small>{member.role === 'OWNER' ? 'Owner' : 'Member'}</small></div>
              {owner && member.role === 'MEMBER' && (
                <button className="text-button" disabled={busy} onClick={() => {
                  if (!window.confirm(`Remove ${member.email} from this household?`)) return;
                  void change(async () => {
                    await apiRequest(`${base}/members/${member.profileId}`, { method: 'DELETE' });
                    setDetails(current => current && { ...current, members: current.members.filter(value => value.profileId !== member.profileId) });
                  }, 'Member removed.');
                }}>Remove</button>
              )}
            </li>
          ))}
        </ul>
      </div>
      {!owner && <button className="button secondary-button" disabled={busy} onClick={() => {
        if (!window.confirm('Leave this household?')) return;
        void change(async () => {
          await apiRequest(`${base}/membership`, { method: 'DELETE' });
          await refresh();
        }, 'You left the household.');
      }}>Leave household</button>}
    </section>
  );
}

export function SettingsPage() {
  const { account, signOut } = useAuth();
  const [params] = useSearchParams();
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    document.title = 'Settings | FoodBuddy';
  }, []);

  if (!account) return null;

  return (
    <div className="settings-page">
      <h1>Settings</h1>
      {account.household ? <HouseholdPanel key={account.household.id} account={account} /> : <HouseholdSetup />}
      <NutrientGoalsPanel key={account.id} account={account} requestedDate={params.get('goalDate')} />
      <section className="settings-panel narrow-panel">
        <h2>Account</h2>
        <p className="account-email">{account.email}</p>
        {error && <p role="alert" className="form-error">{error}</p>}
        <button className="button secondary-button" disabled={busy} onClick={async () => {
          setBusy(true);
          setError(null);
          try { await signOut(); } catch (reason) { setError(describeApiError(reason)); }
          finally { setBusy(false); }
        }}>Sign out</button>
      </section>
    </div>
  );
}
