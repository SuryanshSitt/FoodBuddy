import { useEffect } from 'react';
import { Link } from 'react-router';
import { ScanBarcode } from 'lucide-react';

export function ScanPage() {
  useEffect(() => {
    document.title = 'Scan | FoodBuddy';
  }, []);

  return (
    <section className="placeholder-page settings-panel">
      <ScanBarcode aria-hidden="true" size={48} />
      <h1>Barcode scanning is coming soon.</h1>
      <Link to="/pantry" className="button button-link">Open pantry</Link>
    </section>
  );
}
