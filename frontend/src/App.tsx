import { Navigate, Route, Routes } from 'react-router';
import { AppShell } from './components/AppShell';
import { ComingSoonPage } from './pages/ComingSoonPage';
import { ScanPage } from './pages/ScanPage';
import { AuthGate, HouseholdGate } from './components/AuthGate';
import { AuthProvider } from './components/AuthProvider';
import { SignInPage } from './pages/SignInPage';
import { SettingsPage } from './pages/SettingsPage';
import { PantryPage } from './pages/PantryPage';
import { RecipesPage } from './pages/RecipesPage';
import { GenerateRecipePage } from './pages/GenerateRecipePage';
import { NewRecipePage, RecipeDetailPage } from './pages/RecipeDetailPage';

export function App() {
  return (
    <AuthProvider>
      <Routes>
        <Route path="sign-in" element={<SignInPage />} />
        <Route element={<AuthGate />}>
          <Route element={<AppShell />}>
            <Route index element={<Navigate to="/pantry" replace />} />
            <Route element={<HouseholdGate />}>
              <Route path="pantry" element={<PantryPage />} />
              <Route path="recipes" element={<RecipesPage />} />
              <Route path="recipes/new" element={<NewRecipePage />} />
              <Route path="recipes/generate" element={<GenerateRecipePage />} />
              <Route path="recipes/:id" element={<RecipeDetailPage />} />
              <Route path="diary" element={<ComingSoonPage title="Diary" />} />
            </Route>
            <Route path="scan" element={<ScanPage />} />
            <Route path="settings" element={<SettingsPage />} />
            <Route path="*" element={<Navigate to="/pantry" replace />} />
          </Route>
        </Route>
      </Routes>
    </AuthProvider>
  );
}
