import type { Ingredient, IngredientUnit } from './api/ingredients';

export interface CommonIngredient {
  name: string;
  unit: IngredientUnit;
  aliases?: string[];
}

const commonIngredients: CommonIngredient[] = [
  { name: 'Rice', unit: 'GRAM', aliases: ['chawal'] },
  { name: 'Eggs', unit: 'PIECE', aliases: ['egg', 'anda', 'ande'] },
  { name: 'Tomatoes', unit: 'GRAM', aliases: ['tomato', 'tamatar'] },
  { name: 'Onions', unit: 'GRAM', aliases: ['onion', 'pyaz', 'pyaaz'] },
  { name: 'Potatoes', unit: 'GRAM', aliases: ['potato', 'aloo'] },
  { name: 'Milk', unit: 'MILLILITRE', aliases: ['doodh'] },
  { name: 'Okra', unit: 'GRAM', aliases: ['bhindi', 'ladyfinger', 'lady finger'] },
  { name: 'Eggplant', unit: 'GRAM', aliases: ['aubergine', 'brinjal', 'baingan'] },
  { name: 'Bell peppers', unit: 'GRAM', aliases: ['bell pepper', 'capsicum', 'shimla mirch'] },
  { name: 'Cauliflower', unit: 'GRAM', aliases: ['gobi', 'phool gobi'] },
  { name: 'Carrots', unit: 'GRAM', aliases: ['carrot', 'gajar'] },
  { name: 'Spinach', unit: 'GRAM', aliases: ['palak'] },
  { name: 'Green peas', unit: 'GRAM', aliases: ['peas', 'matar'] },
  { name: 'Garlic', unit: 'GRAM', aliases: ['lahsun'] },
  { name: 'Ginger', unit: 'GRAM', aliases: ['adrak'] },
  { name: 'Yogurt', unit: 'GRAM', aliases: ['yoghurt', 'curd', 'dahi'] },
  { name: 'Paneer', unit: 'GRAM' },
  { name: 'Coriander leaves', unit: 'GRAM', aliases: ['cilantro', 'fresh coriander', 'hara dhania'] },
  { name: 'Coriander seeds', unit: 'GRAM', aliases: ['whole coriander', 'sabut dhania'] },
  { name: 'Cumin seeds', unit: 'GRAM', aliases: ['jeera', 'whole cumin'] },
  { name: 'Chickpeas', unit: 'GRAM', aliases: ['garbanzo beans', 'chana', 'kabuli chana'] },
  { name: 'Red lentils', unit: 'GRAM', aliases: ['masoor dal'] },
  { name: 'Whole wheat flour', unit: 'GRAM', aliases: ['atta'] },
  { name: 'All-purpose flour', unit: 'GRAM', aliases: ['maida'] },
  { name: 'Cooking oil', unit: 'MILLILITRE' },
  { name: 'Salt', unit: 'GRAM', aliases: ['namak'] },
];

function searchKey(name: string) {
  return name.normalize('NFKD').toLowerCase().replace(/\p{M}/gu, '').replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
}

function terms(ingredient: CommonIngredient) {
  return [ingredient.name, ...(ingredient.aliases ?? [])].map(searchKey);
}

function editDistance(first: string, second: string) {
  let row = Array.from({ length: second.length + 1 }, (_, index) => index);
  for (let i = 0; i < first.length; i += 1) {
    const next = [i + 1];
    for (let j = 0; j < second.length; j += 1) {
      next.push(Math.min(next[j] + 1, row[j + 1] + 1, row[j] + Number(first[i] !== second[j])));
    }
    row = next;
  }
  return row[second.length];
}

function score(term: string, query: string) {
  if (!query || term === query) return 0;
  if (term.startsWith(query) || term.split(' ').some(word => word.startsWith(query))) return 1;
  if (term.includes(query)) return 2;
  const tolerance = query.length >= 7 ? 2 : query.length >= 4 ? 1 : 0;
  if (tolerance && Math.abs(term.length - query.length) <= tolerance && editDistance(term, query) <= tolerance) return 3;
  return Infinity;
}

const commonEntries = commonIngredients.map(item => ({ item, names: terms(item) }));

export function findIngredientSuggestions(query: string, savedIngredients: Ingredient[]) {
  const key = searchKey(query);
  const savedEntries = savedIngredients.map(item => {
    const name = searchKey(item.name);
    return { item, names: commonEntries.find(entry => entry.names.includes(name))?.names ?? [name] };
  });
  const savedNames = new Set(savedEntries.flatMap(entry => entry.names));
  function matches<T>(entries: { item: T; names: string[] }[]) {
    return entries.map(entry => ({ item: entry.item, rank: Math.min(...entry.names.map(name => score(name, key))) }))
      .filter(entry => Number.isFinite(entry.rank))
      .sort((first, second) => first.rank - second.rank)
      .slice(0, 6)
      .map(entry => entry.item);
  }
  return {
    saved: key ? matches(savedEntries) : [],
    common: matches(commonEntries.filter(entry => !entry.names.some(name => savedNames.has(name)))),
  };
}
