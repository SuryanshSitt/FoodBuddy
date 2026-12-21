export function Pagination({ page, totalPages, onPageChange, label, disabled }: {
  page: number; totalPages: number; onPageChange: (page: number) => void; label: string; disabled?: boolean;
}) {
  if (totalPages <= 1) return null;
  return (
    <nav className="pagination" aria-label={label}>
      <button className="button secondary-button" disabled={disabled || page === 0} onClick={() => onPageChange(page - 1)}>Previous</button>
      <span>Page {page + 1} of {totalPages}</span>
      <button className="button secondary-button" disabled={disabled || page + 1 >= totalPages} onClick={() => onPageChange(page + 1)}>Next</button>
    </nav>
  );
}
