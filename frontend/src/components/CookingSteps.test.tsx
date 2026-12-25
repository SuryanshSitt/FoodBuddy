import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { CookingSteps, splitInstructions } from './CookingSteps';

it('recognizes list markers and plain sentences without removing measurements', () => {
  expect(splitInstructions('Step 1: Add 1.5 cups. Stir well. Step 2: Simmer.')).toEqual(['Add 1.5 cups. Stir well.', 'Simmer.']);
  expect(splitInstructions('1. Boil.\r\n2) Drain.')).toEqual(['Boil.', 'Drain.']);
  expect(splitInstructions('• Heat the pan.\n• Add basil.')).toEqual(['Heat the pan.', 'Add basil.']);
  expect(splitInstructions('Divide by 2. Serve warm.')).toEqual(['Divide by 2.', 'Serve warm.']);
  expect(splitInstructions('   ')).toEqual([]);
});

it('shares progress between the checklist and cook mode, including undo and reset', () => {
  render(<CookingSteps instructions="Wash the rice. Add water. Simmer gently." />);
  function click(name: string | RegExp) {
    fireEvent.click(screen.getByRole('button', { name }));
  }
  const progress = screen.getByRole('progressbar', { name: 'Cooking progress' });
  click(/Step 1.*Wash/);
  expect(progress).toHaveAttribute('value', '1');
  click('Cook mode');
  expect(screen.getByText('Step 2 of 3')).toBeInTheDocument();
  click('Previous');
  expect(screen.getByText('Step 1 of 3')).toBeInTheDocument();
  click('Done & next');
  expect(progress).toHaveAttribute('value', '1');
  click('Done & next');
  expect(screen.getByText('Step 3 of 3')).toBeInTheDocument();
  click('All steps');
  click(/Step 2.*Add/);
  expect(progress).toHaveAttribute('value', '1');
  click('Cook mode');
  click('Done & next');
  click('Finish steps');
  expect(screen.getByRole('status')).toHaveTextContent('All steps done');
  click('Reset steps');
  expect(progress).toHaveAttribute('value', '0');
});
