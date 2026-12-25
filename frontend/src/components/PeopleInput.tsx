import { Minus, Plus, Users } from 'lucide-react';

export function parsePeople(value: string) {
  const count = Number(value);
  return Number.isInteger(count) && count > 0 && count <= 2147483647 ? count : null;
}

export function PeopleInput({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  const count = parsePeople(value);
  const valid = count !== null;
  return (
    <div className="people-input">
      <label htmlFor="people-count"><Users size={18} aria-hidden="true" />Number of people</label>
      <div className="stepper">
        <button type="button" aria-label="Decrease number of people" disabled={!count || count === 1}
          onClick={() => count && onChange(String(count - 1))}><Minus size={17} aria-hidden="true" /></button>
        <input type="number" required min="1" max="2147483647" step="1" inputMode="numeric"
          id="people-count"
          value={value} aria-invalid={!valid} aria-describedby={!valid ? 'people-error' : undefined}
          onChange={event => onChange(event.target.value)} />
        <button type="button" aria-label="Increase number of people" disabled={count === 2147483647}
          onClick={() => onChange(String((count ?? 0) + 1))}><Plus size={17} aria-hidden="true" /></button>
      </div>
      {!valid && <p id="people-error" role="alert" className="form-error">Enter a positive whole number of people.</p>}
    </div>
  );
}
