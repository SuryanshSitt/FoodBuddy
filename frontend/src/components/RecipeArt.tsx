const dishes = [
  { kind: 'salad', words: /\b(salads?|slaw|greens|kachumber|raita)\b/i },
  { kind: 'toast', words: /\b(toast|sandwich(es)?|wraps?|burgers?|bread|panini)\b/i },
  { kind: 'pot', words: /\b(soup|stew|curry|dal|daal|broth|masala|chili|gravy)\b/i },
  { kind: 'rice', words: /\b(rice|pulao|pilaf|biryani|risotto|quinoa|poha|grain|khichdi)\b/i },
  { kind: 'pan', words: /\b(eggs?|omelette|omelet|scramble|fried|skillet|fry|pancakes?|sauté)\b/i },
];

export function RecipeArt({ title }: { title: string }) {
  const kind = dishes.find(dish => dish.words.test(title))?.kind ?? 'pot';
  return <span aria-hidden="true" className={`recipe-art art-${kind}`}><span className="kitchen-art" /></span>;
}
