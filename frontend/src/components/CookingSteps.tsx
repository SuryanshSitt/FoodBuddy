import { useState } from 'react';
import { ArrowLeft, ArrowRight, Check, ChefHat, ListOrdered, RotateCcw } from 'lucide-react';

// Accept the numbered lists, bullet lists and plain prose found in saved recipes.
export function splitInstructions(text: string) {
  // Match list markers only at a line or sentence boundary so "Divide by 2. Stir." keeps the 2.
  const marker = /(?:^|(?<=[.!?])\s+)[ \t]*(?:step\s+\d+[:.)-]?|\d+[.)]|[-*•])[ \t]+/gim;
  const chunks = text.trim().split(marker).map(part => part.trim()).filter(Boolean);
  if (chunks.length > 1) return chunks;
  const body = chunks[0] ?? text.trim();
  const lines = body.split(/\r?\n/).map(line => line.trim()).filter(Boolean);
  if (lines.length > 1) return lines;
  return body.split(/(?<=[.!?])\s+(?=[A-Z])/).filter(Boolean);
}

interface Props {
  instructions: string;
  servingHint?: string;
}

export function CookingSteps({ instructions, servingHint }: Props) {
  const steps = splitInstructions(instructions);
  const [done, setDone] = useState<Set<number>>(new Set());
  const [focused, setFocused] = useState(false);
  const [current, setCurrent] = useState(0);
  if (!steps.length) return null;
  const complete = done.size === steps.length;

  function toggle(index: number) {
    const next = new Set(done);
    if (next.has(index)) next.delete(index);
    else next.add(index);
    setDone(next);
  }

  function advance() {
    const next = new Set(done).add(current);
    setDone(next);
    if (next.size === steps.length) setFocused(false);
    else {
      const following = steps.findIndex((_, index) => index > current && !next.has(index));
      setCurrent(following === -1 ? steps.findIndex((_, index) => !next.has(index)) : following);
    }
  }

  return (
    <section className="settings-panel cooking-steps" aria-labelledby="instructions-heading">
      <div className="panel-heading">
        <h2 id="instructions-heading" tabIndex={-1}><ChefHat aria-hidden="true" />Instructions</h2>
        {complete ? <button type="button" className="button secondary-button" onClick={() => setDone(new Set())}>
          <RotateCcw size={16} aria-hidden="true" />Reset steps
        </button> : <button type="button" className="button secondary-button" onClick={() => {
          if (!focused) setCurrent(steps.findIndex((_, index) => !done.has(index)));
          setFocused(!focused);
        }}>
          {focused ? <><ListOrdered size={17} aria-hidden="true" />All steps</> : <><ChefHat size={17} aria-hidden="true" />Cook mode</>}
        </button>}
      </div>
      {servingHint && <p className="field-hint">{servingHint}</p>}
      <div className="step-progress">
        <progress aria-label="Cooking progress" value={done.size} max={steps.length} />
        <span role="status">{complete ? 'All steps done' : `${done.size} of ${steps.length} done`}</span>
      </div>
      {focused ? <div className="step-focus">
        <div aria-live="polite" aria-atomic="true">
          <strong>Step {current + 1} of {steps.length}</strong>
          <p>{steps[current]}</p>
        </div>
        <div className="form-actions">
          <button type="button" className="button secondary-button" disabled={current === 0} onClick={() => setCurrent(current - 1)}>
            <ArrowLeft size={16} aria-hidden="true" />Previous
          </button>
          <button type="button" className="button" onClick={advance}>
            {done.size + Number(!done.has(current)) === steps.length ? 'Finish steps' : 'Done & next'}
            <ArrowRight size={16} aria-hidden="true" />
          </button>
        </div>
      </div> : <ol className="step-list">
        {steps.map((step, index) => (
          <li key={index}>
            <button type="button" aria-pressed={done.has(index)} onClick={() => toggle(index)}>
              <span className="step-number" aria-hidden="true">{done.has(index) ? <Check size={18} /> : index + 1}</span>
              <span><span className="visually-hidden">Step {index + 1}. </span>{step}</span>
            </button>
          </li>
        ))}
      </ol>}
    </section>
  );
}
