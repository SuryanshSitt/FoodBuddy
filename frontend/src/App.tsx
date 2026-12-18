import { Navigate, Route, Routes } from 'react-router';
import { AppShell } from './components/AppShell';
import { ComingSoonPage } from './pages/ComingSoonPage';
import { ScanPage } from './pages/ScanPage';

export function App() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route index element={<Navigate to="/pantry" replace />} />
        <Route path="pantry" element={<ComingSoonPage title="Pantry" />} />
        <Route path="recipes" element={<ComingSoonPage title="Recipes" />} />
        <Route path="diary" element={<ComingSoonPage title="Diary" />} />
        <Route path="scan" element={<ScanPage />} />
        <Route path="settings" element={<ComingSoonPage title="Settings" />} />
        <Route path="*" element={<Navigate to="/pantry" replace />} />
      </Route>
    </Routes>
  );
}
