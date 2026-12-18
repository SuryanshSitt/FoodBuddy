import { useEffect } from 'react';

interface ComingSoonPageProps {
  title: string;
}

export function ComingSoonPage({ title }: ComingSoonPageProps) {
  useEffect(() => {
    document.title = `${title} | FoodBuddy`;
  }, [title]);

  return (
    <section className="placeholder-page">
      <h1>{title}</h1>
      <p>Coming soon.</p>
    </section>
  );
}
