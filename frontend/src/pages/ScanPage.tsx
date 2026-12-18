import { useEffect } from 'react';

export function ScanPage() {
  useEffect(() => {
    document.title = 'Scan | FoodBuddy';
  }, []);

  return (
    <section className="placeholder-page">
      <h1>Barcode scanning is coming soon.</h1>
    </section>
  );
}
